package com.travel_system.backend_app.service;

import com.travel_system.backend_app.guards.CustomerAccessGuard;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.security.JwtTokenProvider;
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
import com.travel_system.backend_app.repository.PermissionsRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import com.travel_system.backend_app.security.dto.RefreshTokenClaims;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Service
public class AuthService {
    private final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserAccountRepository userAccountRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final PermissionsRepository permissionsRepository;

    private final PasswordEncoder passwordEncoder;

    private final CustomerAccessGuard customerAccessGuard;

    private final PermissionsService permissionsService;
    private final RefreshTokenService refreshTokenService;
    private final CustomerTimeService customerTimeService;
    private final UserProfileResolver userProfileResolver;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserActivityService userActivityService;
    private final PasswordRecoveryService passwordRecoveryService;

    private final ApplicationEventPublisher eventPublisher;

    public AuthService(UserAccountRepository userAccountRepository, EmailVerificationTokenRepository emailVerificationTokenRepository, PermissionsRepository permissionsRepository, PasswordEncoder passwordEncoder, CustomerAccessGuard customerAccessGuard, PermissionsService permissionsService, RefreshTokenService refreshTokenService, CustomerTimeService customerTimeService, UserProfileResolver userProfileResolver, AuthenticationManager authenticationManager, JwtTokenProvider jwtTokenProvider, UserActivityService userActivityService, PasswordRecoveryService passwordRecoveryService, ApplicationEventPublisher eventPublisher) {
        this.userAccountRepository = userAccountRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.permissionsRepository = permissionsRepository;
        this.passwordEncoder = passwordEncoder;
        this.customerAccessGuard = customerAccessGuard;
        this.permissionsService = permissionsService;
        this.refreshTokenService = refreshTokenService;
        this.customerTimeService = customerTimeService;
        this.userProfileResolver = userProfileResolver;
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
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

        // adiciona a role inicial ao usuário
        permissionsService.assignPermissions(userAccount, UserAccountType.UNASSIGNED);

        try {
            userAccountRepository.saveAndFlush(userAccount);
        } catch (DataIntegrityViolationException e) {
            /*
            * cai no catch apenas se for em concorrência e o banco barra pela constraint de unique email
            * ademais, são dados novos os restantes
            * */
            throw new DuplicateResourceException("Esse email já existe no sistema");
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
        } catch (InternalAuthenticationServiceException e) {
            // falha interna (ex: banco indisponível), não deve ser tratada como credencial inválida
            throw e;
        } catch (AuthenticationException e) {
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

        // verifica a integridade do customer para usuários de domínio apenas
        if (userAccount.getUserAccountType() != UserAccountType.PLATFORM_ADMINISTRATOR && userAccount.getUserAccountType() != UserAccountType.UNASSIGNED) {
            customerAccessGuard.assertActive(customerId);
        }

        // extrai as ROLES
        List<String> roles = userAccount.getPermissions().stream()
                .map(Permissions::getDescription).toList();

        // realiza o registro de atividade
        userActivityService.recordActivity(userAccount.getId());

        RefreshTokenService.RefreshSession refreshSession = refreshTokenService.startSession(userAccount.getId());

        IssuedTokens issuedTokens = jwtTokenProvider.issueTokens(userAccount.getId(), roles, customerId, refreshSession);

        return new LoginResponseDTO(userAccount.getEmail(), true, issuedTokens.issuedAt(), issuedTokens.accessExpiresAt(), issuedTokens.accessToken(), issuedTokens.refreshToken());
    }

    @Transactional(noRollbackFor = RefreshTokenReuseDetectedException.class)
    public RefreshTokenResponseDTO refreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BadCredentialsException("Token de refresh não fornecido.");
        }

        RefreshTokenClaims refreshTokenClaims = jwtTokenProvider.decodeRefresh(stripBearerPrefix(refreshToken));

        IssuedTokens issuedTokens = rotateAndIssueTokens(refreshTokenClaims);

        return new RefreshTokenResponseDTO(issuedTokens.accessToken(), issuedTokens.refreshToken(), issuedTokens.accessExpiresAt());
    }

    /*
    * realiza o logout do usuário atualmente logado
    * atua sob o refreshtoken, para garantir que o user seja corretamente deslogado com base no maior tempo
    * de acesso q ele pode ter (provido do refreshToken)
    * */
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            // se falhar retorna sem erro, garantido a idempotencia
            return;
        }

        try {
            RefreshTokenClaims refreshTokenClaims = jwtTokenProvider.decodeRefresh(stripBearerPrefix(refreshToken));

            // log para auditoria
            log.info("[logout] - logout para o user: {}, e a session: {} ", refreshTokenClaims.userAccountId(), refreshTokenClaims.sessionId());

            refreshTokenService.revokeFamily(refreshTokenClaims.sessionId(), TokenRevokedReason.LOGOUT);
        } catch (InvalidJwtAuthenticationToken e) {
            log.debug("[logout] - Caiu no catch, sem session a ser encerrada");
            // se falhar retorna sem erro, garantido a idempotencia
        }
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
    // invalida todas as sessões do da conta, o user precisa realizar login novamente com os novos dados
    public void passwordRecoveryReset(PasswordRecoveryResetDTO dto) {
        // valida a senha
        if (!dto.newPassword().equals(dto.confirmPassword())) {
            throw new BusinessRuleException(BusinessErrorCode.PASSWORDS_MISMATCH, Map.of());
        }

        // validação do token: read, confirm e delete
        passwordRecoveryService.reset(dto);
    }

    private IssuedTokens rotateAndIssueTokens(RefreshTokenClaims refreshTokenClaims) {
        UserAccount userAccount = userAccountRepository.findById(refreshTokenClaims.userAccountId())
                .orElseThrow(() -> new InvalidRefreshTokenException("User não encontrado"));

        // verifica se a conta não está anonimizada
        isAnonymizedAccount(userAccount);

        /*
         * service realiza a validação de quem exatamente está realizando o login e recupera o customerId dela
         * */
        UUID customerId = userProfileResolver.resolveCustomerId(userAccount);

        // verifica a integridade do customer para usuários de domínio apenas
        if (userAccount.getUserAccountType() != UserAccountType.PLATFORM_ADMINISTRATOR && userAccount.getUserAccountType() != UserAccountType.UNASSIGNED) {
            customerAccessGuard.assertActive(customerId);
        }

        // extrai as ROLES
        List<String> roles = userAccount.getPermissions().stream()
                .map(Permissions::getDescription).toList();

        RefreshTokenService.RefreshSession rotate = refreshTokenService.rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId());


        return jwtTokenProvider.issueTokens(userAccount.getId(), roles, customerId, rotate);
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

    private String stripBearerPrefix(String token) {
        return token.startsWith("Bearer ") ? token.substring("Bearer ".length()) : token;
    }

    private Instant instant() {
        return customerTimeService.instant();
    }
    
    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    // remove caracteres não numéricos e normaliza para o formato E.164 brasileiro (+55 + DDD + número)
    private String normalizeTelephone(String telephone) {
        if (telephone == null || telephone.isBlank()) return null;

        String digits = telephone.replaceAll("\\D", "");

        // já informado com o código do país (55 + DDD + número)
        if (digits.startsWith("55") && digits.length() > 11) {
            return "+" + digits;
        }

        return "+55" + digits;
    }
}
