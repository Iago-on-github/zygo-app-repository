package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.TokenConfig;
import com.travel_system.backend_app.events.send_emails.EmailVerificationRequestedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.model.EmailVerificationToken;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.*;
import com.travel_system.backend_app.model.enums.BusinessErrorCode;
import com.travel_system.backend_app.model.enums.Channel;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.EmailVerificationTokenRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Service
public class AuthService {
    private final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserAccountRepository userAccountRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;

    private final PasswordEncoder passwordEncoder;

    private final CustomerTimeService customerTimeService;
    private final UserProfileResolver userProfileResolver;
    private final AuthenticationManager authenticationManager;
    private final TokenConfig tokenConfig;
    private final UserActivityService userActivityService;
    private final PasswordRecoveryService passwordRecoveryService;

    private final ApplicationEventPublisher eventPublisher;

    public AuthService(UserAccountRepository userAccountRepository, EmailVerificationTokenRepository emailVerificationTokenRepository, PasswordEncoder passwordEncoder, CustomerTimeService customerTimeService, UserProfileResolver userProfileResolver, AuthenticationManager authenticationManager, TokenConfig tokenConfig, UserActivityService userActivityService, PasswordRecoveryService passwordRecoveryService, ApplicationEventPublisher eventPublisher) {
        this.userAccountRepository = userAccountRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.customerTimeService = customerTimeService;
        this.userProfileResolver = userProfileResolver;
        this.authenticationManager = authenticationManager;
        this.tokenConfig = tokenConfig;
        this.userActivityService = userActivityService;
        this.passwordRecoveryService = passwordRecoveryService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void registerAccount(UserAccountRegisterDTO accountRegisterDTO) {
        String email = normalizeEmail(accountRegisterDTO.email());

        if (userAccountRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Esse email já existe no sistema");
        }

        // cria e monta o user account
        UserAccount userAccount = new UserAccount();

        userAccount.setEmail(email);
        userAccount.setPassword(passwordEncoder.encode(accountRegisterDTO.password()));
        userAccount.setTermsAcceptedAt(LocalDate.now());
        userAccount.setUserAccountType(UserAccountType.UNASSIGNED);
        userAccount.setEmailVerified(false);
        userAccount.setLastActivityAt(Instant.now());

        try {
            userAccountRepository.saveAndFlush(userAccount);
        } catch (DataIntegrityViolationException e) {
            throw new DataIntegrityViolationException("erro durante a criação de conta: ", e);
        }

        // envia email de verificação
        sendVerificationEmail(userAccount);
    }

    @Transactional
    public void verifyEmail(String token) {
        Instant now = instant();

        if (token == null || token.isBlank()) {
            throw new ErrorWithEmailProcessVerificationException("Link inválido ou expirado");
        }

        // identifica a conta através do token
        EmailVerificationToken verificationToken = emailVerificationTokenRepository.findByTokenHash(HmacTokenService.calculateSimpleHash(token))
                .orElseThrow(() -> new ErrorWithEmailProcessVerificationException("Link inválido ou expirado"));

        // já usado, invalidado por reenvio ou vencido
        if (verificationToken.getUsedAt() != null || verificationToken.getExpiresAt().isBefore(now)) {
            throw new ErrorWithEmailProcessVerificationException("Link inválido ou expirado");
        }

        UserAccount user = userAccountRepository.findById(verificationToken.getUserAccountId())
                .orElseThrow(() -> new ErrorWithEmailProcessVerificationException("Link inválido ou expirado"));

        // consome o token e invalida quaisquer outros pendentes da mesma conta
        verificationToken.setUsedAt(now);
        emailVerificationTokenRepository.invalidatePendingTokens(user.getId(), now);

        if (user.isEmailVerified()) {
            return;
        }

        user.setEmailVerified(true);
        user.setEmailVerifiedAt(now);

    }

    @Transactional
    public void resendVerificationEmail() {
        UserAccount user = userAccountRepository.findUserByEmail(getAuthenticatedUserEmail());

        if (user == null) {
            throw new AccessDeniedException("User não autenticado");
        }

        if (user.isEmailVerified()) {
            throw new EmailAlreadyVerifiedException("E-mail do usuário já verificado");
        }

        // invalida os links anteriores deixando apenas o novo valer
        emailVerificationTokenRepository.invalidatePendingTokens(user.getId(), instant());

        sendVerificationEmail(user);
    }

    @Transactional
    public LoginResponseDTO signing(LoginRequestDTO loginRequestDto) {
        // valdiações
        if (loginRequestDto == null || loginRequestDto.email() == null || loginRequestDto.password() == null) {
            throw new BadCredentialsException("Email ou senha inválidos");
        }

        String email = normalizeEmail(loginRequestDto.email());

        // processa a autenticação
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, loginRequestDto.password()));
        } catch (Exception e) {
            throw new BadCredentialsException("Email ou senha inválidos. Tente novamente");
        }

        var userAccount = userAccountRepository.findUserByEmail(email);

        if (userAccount == null){
            throw new EntityNotFoundException("Email não encontrado. Tente novamente");
        }

        // verifica se a conta não está anonimizada
        isAnonymizedAccount(userAccount);

        /*
        * service realiza a validação de quem exatamente está realizando o login e recupera o customerId dela
        * */
        UUID customerId = userProfileResolver.resolveCustomerId(userAccount);

        // extrai as ROLES
        List<String> roles = userAccount.getPermissions().stream()
                .map(Permissions::getDescription).toList();

        // realiza o registro de atividade
        userActivityService.recordActivity(userAccount.getId());

        // retorna o token
        return tokenConfig.createAccessToken(userAccount.getId(), email, roles, customerId, userAccount.getUserAccountType());
    }

    @Transactional(readOnly = true)
    public RefreshTokenResponseDTO refreshToken(String refreshToken, UUID customerId) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BadCredentialsException("Token de refresh não fornecido.");
        }

        String email = tokenConfig.getSubjectFromToken(refreshToken);

        UserAccount userAccount = userAccountRepository.findUserByEmail(email);

        if (userAccount == null) {
            throw new InvalidRefreshTokenException("UserAccount não encontrado");
        }

        Instant passwordChanged = userAccount.getPasswordChanged();
        Instant issuedAt = tokenConfig.getIssuedAtAsInstant(refreshToken);

        if (issuedAt == null) {
            throw new InvalidRefreshTokenException("A sessão expirou ou foi encerrada. Realize login novamente para continuar");
        }

        // se o token pertencer a uma sessão anterior à troca de senha ele é encerrado
        if (passwordChanged != null && issuedAt.isBefore(passwordChanged)) {
            throw new InvalidRefreshTokenException("A sessão expirou ou foi encerrada. Realize login novamente para continuar");
        }

        // verifica se a conta não está anonimizada
        isAnonymizedAccount(userAccount);

        return tokenConfig.refreshToken(refreshToken, userAccount.getUserAccountType());
    }

    public String passwordRecoveryRequest(PasswordRecoveryRequestDTO dto) {
        // normaliza os identificadores
        String normalizedIdentifier;
        if (dto.channel() == Channel.EMAIL) {
            normalizedIdentifier = normalizeEmail(dto.identifier());
        } else {
            normalizedIdentifier = normalizeTelephone(dto.identifier());
        }

        // chama service externo
        return passwordRecoveryService.issueCode(normalizedIdentifier, dto.channel());
    }

    // confirma que a pessoa realmente tem acesso ao identificador informado, válida o código
    // e retorna um token de redefinição que autoriza a ação de trocar a senha
    public PasswordRecoveryResponseDTO passwordRecoveryVerify(PasswordRecoveryVerifyDTO dto) {
        // normaliza os identificadores
        String normalizedIdentifier;
        if (dto.channel() == Channel.EMAIL) {
            normalizedIdentifier = normalizeEmail(dto.identifier());
        } else {
            normalizedIdentifier = normalizeTelephone(dto.identifier());
        }

        // chama service externo
        return passwordRecoveryService.verify(normalizedIdentifier, dto.channel(), dto.code());
    }

    // realiza a troca efetiva da senha do usuário com token de redefinição
    // invalida todas as sessões do da conta
    public AuthTokens passwordRecoveryReset(PasswordRecoveryResetDTO dto) {
        // valida a senha
        if (!dto.newPassword().equals(dto.confirmPassword())) {
            throw new BusinessRuleException(BusinessErrorCode.PASSWORDS_MISMATCH, Map.of());
        }

        // validação do token: read, confirm e delete
        UserAccount userAccount = passwordRecoveryService.reset(dto);

        /*
         * service realiza a validação de quem exatamente está realizando o login e recupera o customerId dela
         * */
        UUID customerId = userProfileResolver.resolveCustomerId(userAccount);

        List<String> roles = userAccount.getPermissions().stream()
                .map(Permissions::getDescription).toList();

        LoginResponseDTO tokens = tokenConfig.createAccessToken(userAccount.getId(), userAccount.getEmail(), roles, customerId, userAccount.getUserAccountType());

        return new AuthTokens(tokens.accessToken(), tokens.refreshToken());
    }

    private void sendVerificationEmail(UserAccount userAccount) {
        String pureToken = HmacTokenService.generateRandomPureToken();

        String simplePureToken = HmacTokenService.calculateSimpleHash(pureToken);

        Instant expiresAt = instant().plus(Duration.ofHours(24));

        EmailVerificationToken emailVerificationToken = new EmailVerificationToken();

        emailVerificationToken.setTokenHash(simplePureToken);
        emailVerificationToken.setUserAccountId(userAccount.getId());
        emailVerificationToken.setExpiresAt(expiresAt);
        emailVerificationToken.setCreatedAt(instant());

        emailVerificationTokenRepository.save(emailVerificationToken);

        // publica evento
        eventPublisher.publishEvent(new EmailVerificationRequestedEvent(userAccount.getId(), userAccount.getEmail(), pureToken, emailVerificationToken.getExpiresAt()));
    }

    private void isAnonymizedAccount(UserAccount userAccount) {
        if (userAccount.getAnonymizedAt() != null) {
            throw new AccountAnonymizedException("A sua conta foi anonimizada pelo sistema em: " + userAccount.getAnonymizedAt());
        }
    }

    private Instant instant() {
        return customerTimeService.instant();
    }
    
    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }

    // remove caracteres não numéricos e adiciona o prefixo +
    private String normalizeTelephone(String telephone) {
        if (telephone == null || telephone.isBlank()) return null;

        String digits = telephone.replaceAll("\\D", "");

        return "+" + digits;
    }
}
