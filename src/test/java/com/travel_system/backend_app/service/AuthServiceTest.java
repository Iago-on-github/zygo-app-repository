package com.travel_system.backend_app.service;

import com.google.firebase.auth.multitenancy.Tenant;
import com.travel_system.backend_app.events.send_emails.EmailVerificationRequestedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.guards.CustomerAccessGuard;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.model.EmailVerificationToken;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.*;
import com.travel_system.backend_app.model.enums.BusinessErrorCode;
import com.travel_system.backend_app.model.enums.Channel;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.EmailVerificationTokenRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import com.travel_system.backend_app.security.dto.RefreshTokenClaims;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @BeforeEach
    void setUp() {
        userAccount = new UserAccount(
                UUID.randomUUID(),
                "user@email.com",
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.STUDENT,
                true,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS),
                LocalDate.now().minusDays(30),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS)
        );

        emailVerificationToken = new EmailVerificationToken(
                UUID.randomUUID(),
                userAccount.getId(),
                HmacTokenService.calculateSimpleHash("original_mock_token"),
                Instant.now().plus(23, ChronoUnit.HOURS),
                null,
                Instant.now().minus(1, ChronoUnit.HOURS)
        );
    }

    @InjectMocks
    private AuthService authService;

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private PermissionsService permissionsService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private UserProfileResolver userProfileResolver;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private UserActivityService userActivityService;
    @Mock
    private PasswordRecoveryService passwordRecoveryService;

    @Mock
    private CustomerAccessGuard customerAccessGuard;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private UserAccount userAccount;
    private EmailVerificationToken emailVerificationToken;

    private final ArgumentCaptor<UserAccount> accountArgCaptor = ArgumentCaptor.forClass(UserAccount.class);

    @Nested
    class registerAccount {
        UserAccountRegisterDTO dto;

        @BeforeEach
        void setUp() {
            dto = new UserAccountRegisterDTO("newAccountToTest@gmail.com", "1234567", true);
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve registrar uma nova conta como unassigned e email não verificado")
            void shouldRegisterAccountAsUnassignedWithUnverifiedEmail() {
                String encodedPassword = "amksdadc3846$%$6Jahda";

                when(passwordEncoder.encode(dto.password())).thenReturn(encodedPassword);
                when(customerTimeService.instant()).thenReturn(Instant.now());

                authService.registerAccount(dto);

                verify(userAccountRepository, times(1)).saveAndFlush(accountArgCaptor.capture());
                UserAccount savedValue = accountArgCaptor.getValue();

                assertEquals(UserAccountType.UNASSIGNED, savedValue.getUserAccountType());
                assertEquals(encodedPassword, savedValue.getPassword());

                assertFalse(savedValue.isEmailVerified());

                assertNotNull(savedValue.getTermsAcceptedAt());
                assertNotNull(savedValue.getLastActivityAt());

                verify(permissionsService, times(1)).assignPermissions(any(UserAccount.class), eq(UserAccountType.UNASSIGNED));                                                                                                                                  verify(passwordEncoder, times(1)).encode(any());
                verify(userAccountRepository, times(1)).saveAndFlush(any());
                verify(emailVerificationTokenRepository, times(1)).save(any(EmailVerificationToken.class));

                verify(eventPublisher, times(1)).publishEvent(any(EmailVerificationRequestedEvent.class));
            }

            private static Stream<Arguments> unnormalizedEmailProvider() {
                return Stream.of(
                        Arguments.of(" teste@gmail.com "),
                        Arguments.of(" teStE@gmaIl.coM")
                );
            }

            @ParameterizedTest
            @MethodSource("unnormalizedEmailProvider")
            void shouldNormalizeEmailBeforeCheckingAndSaving(String email) {
                dto = new UserAccountRegisterDTO(email, "1234567", true);

                when(passwordEncoder.encode(dto.password())).thenReturn("732687%%23dsad");
                when(customerTimeService.instant()).thenReturn(Instant.now());

                authService.registerAccount(dto);

                verify(userAccountRepository, times(1)).saveAndFlush(accountArgCaptor.capture());
                UserAccount savedValue = accountArgCaptor.getValue();

                assertEquals("teste@gmail.com", savedValue.getEmail());

                verify(userAccountRepository, times(1)).saveAndFlush(any());
            }

            @Test
            @DisplayName("deve retornar a senha com encoding antes de salva-la")
            void shouldEncodePasswordBeforeSaving() {
                String encodedPassword = "amksdadc3846$%$6Jahda";

                when(passwordEncoder.encode(dto.password())).thenReturn(encodedPassword);
                when(customerTimeService.instant()).thenReturn(Instant.now());

                authService.registerAccount(dto);

                verify(userAccountRepository, times(1)).saveAndFlush(accountArgCaptor.capture());
                UserAccount savedValue = accountArgCaptor.getValue();

                assertEquals(encodedPassword, savedValue.getPassword());

                verify(userAccountRepository, times(1)).saveAndFlush(any());
                verify(passwordEncoder, times(1)).encode(any());
            }

            @Test
            void shouldAssignUnassignedPermission() {
                String encodedPassword = "amksdadc3846$%$6Jahda";

                when(passwordEncoder.encode(dto.password())).thenReturn(encodedPassword);
                when(customerTimeService.instant()).thenReturn(Instant.now());

                authService.registerAccount(dto);

                verify(userAccountRepository, times(1)).saveAndFlush(accountArgCaptor.capture());
                UserAccount savedValue = accountArgCaptor.getValue();

                assertEquals(UserAccountType.UNASSIGNED, savedValue.getUserAccountType());

                verify(permissionsService, times(1)).assignPermissions(any(UserAccount.class), eq(UserAccountType.UNASSIGNED));                                                                                                                                  verify(passwordEncoder, times(1)).encode(any());
                verify(userAccountRepository, times(1)).saveAndFlush(any());

            }

            @Test
            @DisplayName("deve salvar o token de verificação com HASH e publicar o evento")
            void shouldSaveVerificationTokenWithHashAndPublishEvent() {
                Instant now = Instant.now();
                UUID accountId = UUID.randomUUID();

                when(passwordEncoder.encode(dto.password())).thenReturn("amksdadc3846$%$6Jahda");
                when(customerTimeService.instant()).thenReturn(now);

                // simula o banco gerando o id da conta ao salvar
                when(userAccountRepository.saveAndFlush(any(UserAccount.class))).thenAnswer(invocation -> {
                    UserAccount account = invocation.getArgument(0);
                    account.setId(accountId);
                    return account;
                });

                authService.registerAccount(dto);

                ArgumentCaptor<EmailVerificationToken> tokenArgCaptor = ArgumentCaptor.forClass(EmailVerificationToken.class);
                ArgumentCaptor<EmailVerificationRequestedEvent> eventArgCaptor = ArgumentCaptor.forClass(EmailVerificationRequestedEvent.class);

                verify(emailVerificationTokenRepository, times(1)).save(tokenArgCaptor.capture());
                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());

                EmailVerificationToken savedToken = tokenArgCaptor.getValue();
                EmailVerificationRequestedEvent event = eventArgCaptor.getValue();

                // o banco guarda apenas o hash, o token puro segue somente no evento
                assertNotNull(event.pureToken());
                assertNotEquals(event.pureToken(), savedToken.getTokenHash());
                assertEquals(HmacTokenService.calculateSimpleHash(event.pureToken()), savedToken.getTokenHash());

                // token vinculado à conta criada, ainda não usado e válido por 24 horas
                assertEquals(accountId, savedToken.getUserAccountId());
                assertNull(savedToken.getUsedAt());
                assertEquals(now, savedToken.getCreatedAt());
                assertEquals(now.plus(24, ChronoUnit.HOURS), savedToken.getExpiresAt());

                // evento com os dados da conta e a mesma expiração do token
                assertEquals(accountId, event.userAccountId());
                assertEquals("newaccounttotest@gmail.com", event.email());
                assertEquals(savedToken.getExpiresAt(), event.expiresAt());
            }
        }

        @Test
        void shouldThrowDuplicateResourceExceptionWhenEmailAlreadyExists() {
            when(userAccountRepository.existsByEmail(any())).thenReturn(true);

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> authService.registerAccount(dto));

            assertEquals("Esse email já existe no sistema", ex.getMessage());

            verifyNoMoreInteractions(userAccountRepository);

            verifyNoInteractions(passwordEncoder, permissionsService, emailVerificationTokenRepository, eventPublisher);
        }

        @Test
        void shouldThrowDuplicateResourceExceptionWhenConcurrentRegistrationHitsUniqueConstraint() {
            // o banco barra pela constraint e o service deve traduzir para DuplicateResourceException
            when(userAccountRepository.saveAndFlush(any(UserAccount.class))).thenThrow(new DataIntegrityViolationException("uk_user_account_email"));
            when(passwordEncoder.encode(dto.password())).thenReturn("aisdh3234##$$");

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> authService.registerAccount(dto));

            assertEquals("Esse email já existe no sistema", ex.getMessage());

            verify(userAccountRepository, times(1)).saveAndFlush(any());

            verifyNoInteractions(emailVerificationTokenRepository, eventPublisher);
        }
    }

    @Nested
    class verifyEmail {
        private String originalToken = "original_mock_token";
        private String calculatedSimpleHash = HmacTokenService.calculateSimpleHash(originalToken);

        @Nested
        class successCases {

            @Test
            void shouldVerifyEmailWhenTokenIsValid() {
                Instant now = Instant.now();

                userAccount.setEmailVerified(false);
                userAccount.setEmailVerifiedAt(null);

                when(customerTimeService.instant()).thenReturn(now);
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.of(emailVerificationToken));
                when(userAccountRepository.findById(emailVerificationToken.getUserAccountId())).thenReturn(Optional.of(userAccount));
                when(emailVerificationTokenRepository.invalidatePendingTokens(userAccount.getId(), now)).thenReturn(1);

                authService.verifyEmail(originalToken);

                assertTrue(userAccount.isEmailVerified());
                assertEquals(now, userAccount.getEmailVerifiedAt());

                assertEquals(now, emailVerificationToken.getUsedAt());

                verify(emailVerificationTokenRepository, times(1)).invalidatePendingTokens(eq(userAccount.getId()), eq(now));

            }

            @Test
            @DisplayName("deve analisar o token pelo HASH e não pelo valor puro")
            void shouldLookUpTokenByHashNotByPlainValue() {
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.of(emailVerificationToken));
                when(userAccountRepository.findById(emailVerificationToken.getUserAccountId())).thenReturn(Optional.of(userAccount));
                
                authService.verifyEmail(originalToken);
                
                verify(emailVerificationTokenRepository, times(1)).findByTokenHash(eq(calculatedSimpleHash));
                verify(emailVerificationTokenRepository, never()).findByTokenHash(originalToken);
            }

            @Test
            @DisplayName("deve consumir o token sem mudar o campo 'verifiedAt' quando o email já estiver verificado")
            void shouldConsumeTokenWithoutChangingVerifiedAtWhenEmailAlreadyVerified() {
                Instant now = Instant.now();
                Instant fiveDaysBefore = Instant.now().minus(5, ChronoUnit.DAYS);

                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(fiveDaysBefore);

                when(customerTimeService.instant()).thenReturn(now);
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.of(emailVerificationToken));
                when(userAccountRepository.findById(emailVerificationToken.getUserAccountId())).thenReturn(Optional.of(userAccount));
                when(emailVerificationTokenRepository.invalidatePendingTokens(userAccount.getId(), now)).thenReturn(1);

                authService.verifyEmail(originalToken);

                // email continua como true
                assertTrue(userAccount.isEmailVerified());
                assertEquals(fiveDaysBefore, userAccount.getEmailVerifiedAt());

                // deve ter sido usado nesse momento
                assertEquals(now, emailVerificationToken.getUsedAt());
            }

            @Test
            @DisplayName("deve aceitar o token quando a expiração for exatamente igual ao momento atual")
            void shouldAcceptTokenWhenExpiresAtEqualsNow() {
                Instant now = Instant.now();

                String tokenHash = HmacTokenService.calculateSimpleHash(originalToken);

                // expira exatamente no momento da verificação
                emailVerificationToken = new EmailVerificationToken(
                        UUID.randomUUID(),
                        userAccount.getId(),
                        tokenHash,
                        now,
                        null,
                        now.minus(24, ChronoUnit.HOURS)
                );
                userAccount.setEmailVerified(false);
                userAccount.setEmailVerifiedAt(null);

                when(customerTimeService.instant()).thenReturn(now);
                when(emailVerificationTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(emailVerificationToken));
                when(userAccountRepository.findById(emailVerificationToken.getUserAccountId())).thenReturn(Optional.of(userAccount));

                assertDoesNotThrow(() -> authService.verifyEmail(originalToken));

                // token consumido e email verificado no mesmo instante
                assertEquals(now, emailVerificationToken.getUsedAt());
                assertTrue(userAccount.isEmailVerified());
                assertEquals(now, userAccount.getEmailVerifiedAt());

                verify(emailVerificationTokenRepository, times(1)).invalidatePendingTokens(userAccount.getId(), now);
            }
        }
        
        @Nested
        class failureCases {

            @ParameterizedTest
            @NullAndEmptySource
            void shouldThrowWhenTokenIsNullOrBlank(String token) {
                when(customerTimeService.instant()).thenReturn(Instant.now());

                ErrorWithEmailProcessVerificationException ex = assertThrows(ErrorWithEmailProcessVerificationException.class, () -> authService.verifyEmail(token));

                assertEquals("Link inválido ou expirado", ex.getMessage());

                verify(customerTimeService, times(1)).instant();

                verifyNoInteractions(emailVerificationTokenRepository, userAccountRepository);
            }

            @Test
            void shouldThrowWhenTokenNotFound() {
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.empty());

                ErrorWithEmailProcessVerificationException ex = assertThrows(ErrorWithEmailProcessVerificationException.class, () -> authService.verifyEmail(originalToken));

                assertEquals("Link inválido ou expirado", ex.getMessage());

                verify(customerTimeService, times(1)).instant();
                verify(emailVerificationTokenRepository, times(1)).findByTokenHash(eq(calculatedSimpleHash));

            }

            @Test
            void shouldThrowWhenTokenAlreadyUsed() {
                emailVerificationToken.setUsedAt(Instant.now().minus(15, ChronoUnit.MINUTES));

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.of(emailVerificationToken));

                ErrorWithEmailProcessVerificationException ex = assertThrows(ErrorWithEmailProcessVerificationException.class, () -> authService.verifyEmail(originalToken));

                assertEquals("Link inválido ou expirado", ex.getMessage());

                verify(customerTimeService, times(1)).instant();
                verify(emailVerificationTokenRepository, times(1)).findByTokenHash(eq(calculatedSimpleHash));

            }

            @Test
            void shouldThrowWhenTokenIsExpired() {
                emailVerificationToken.setExpiresAt(Instant.now().minus(15, ChronoUnit.MINUTES));

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.of(emailVerificationToken));

                ErrorWithEmailProcessVerificationException ex = assertThrows(ErrorWithEmailProcessVerificationException.class, () -> authService.verifyEmail(originalToken));

                assertEquals("Link inválido ou expirado", ex.getMessage());

                verify(customerTimeService, times(1)).instant();
                verify(emailVerificationTokenRepository, times(1)).findByTokenHash(eq(calculatedSimpleHash));

                // parou na checagem de expiração, sem consumir o token
                assertNull(emailVerificationToken.getUsedAt());
                verifyNoInteractions(userAccountRepository);

            }

            @Test
            @DisplayName("o token não pode ser consumido")
            void shouldThrowWhenUserAccountNotFound() {
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(emailVerificationTokenRepository.findByTokenHash(calculatedSimpleHash)).thenReturn(Optional.of(emailVerificationToken));
                when(userAccountRepository.findById(emailVerificationToken.getUserAccountId())).thenReturn(Optional.empty());

                ErrorWithEmailProcessVerificationException ex = assertThrows(ErrorWithEmailProcessVerificationException.class, () -> authService.verifyEmail(originalToken));

                assertEquals("Link inválido ou expirado", ex.getMessage());

                assertNull(emailVerificationToken.getUsedAt());

                verify(emailVerificationTokenRepository, never()).invalidatePendingTokens(any(), any());

                verify(customerTimeService, times(1)).instant();
                verify(emailVerificationTokenRepository, times(1)).findByTokenHash(eq(calculatedSimpleHash));

            }
        }
    }

    @Nested
    class resendVerificationEmail {
        private String authenticatedUserEmail = "test@gmail.com";

        @BeforeEach
        void setUp() {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    authenticatedUserEmail,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_UNASSIGNED"))));
        }

        @AfterEach
        void tearDown() {
            SecurityContextHolder.clearContext();
        }

        @Test
        @DisplayName("Deve invalidar os tokens pendentes antes de realizar um novo envio")
        void shouldInvalidatePendingTokensBeforeSendingNewOne() {
            Instant now = Instant.now();

            userAccount.setEmailVerified(false);
            userAccount.setEmailVerifiedAt(null);

            when(customerTimeService.instant()).thenReturn(now);
            when(userAccountRepository.findUserByEmail(authenticatedUserEmail)).thenReturn(userAccount);

            authService.resendVerificationEmail();

            ArgumentCaptor<EmailVerificationToken> emailVerifyTkArgCaptor = ArgumentCaptor.forClass(EmailVerificationToken.class);
            ArgumentCaptor<EmailVerificationRequestedEvent> eventArgCaptor = ArgumentCaptor.forClass(EmailVerificationRequestedEvent.class);

            // a ordem importa: invalidar depois do save derrubaria também o token novo
            InOrder inOrder = inOrder(emailVerificationTokenRepository, eventPublisher);
            inOrder.verify(emailVerificationTokenRepository, times(1)).invalidatePendingTokens(userAccount.getId(), now);
            inOrder.verify(emailVerificationTokenRepository, times(1)).save(emailVerifyTkArgCaptor.capture());
            inOrder.verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());

            EmailVerificationToken savedValue = emailVerifyTkArgCaptor.getValue();
            EmailVerificationRequestedEvent event = eventArgCaptor.getValue();

            // novo token pendente, vinculado à conta e válido por 24 horas
            assertEquals(userAccount.getId(), savedValue.getUserAccountId());
            assertNull(savedValue.getUsedAt());
            assertEquals(now, savedValue.getCreatedAt());
            assertEquals(now.plus(24, ChronoUnit.HOURS), savedValue.getExpiresAt());

            // o evento leva o token puro correspondente ao hash salvo
            assertEquals(HmacTokenService.calculateSimpleHash(event.pureToken()), savedValue.getTokenHash());
            assertEquals(userAccount.getId(), event.userAccountId());
            assertEquals(userAccount.getEmail(), event.email());
            assertEquals(savedValue.getExpiresAt(), event.expiresAt());

            verify(userAccountRepository, times(1)).findUserByEmail(authenticatedUserEmail);
        }

        @Test
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
            SecurityContextHolder.clearContext();

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> authService.resendVerificationEmail());

            // mensagem do resolver, antes de qualquer consulta ao banco
            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(userAccountRepository, emailVerificationTokenRepository, eventPublisher);
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenUserNotFound() {
            when(userAccountRepository.findUserByEmail(authenticatedUserEmail)).thenReturn(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> authService.resendVerificationEmail());

            assertEquals("User não autenticado", ex.getMessage());

            verify(userAccountRepository, times(1)).findUserByEmail(authenticatedUserEmail);
            verifyNoInteractions(emailVerificationTokenRepository, eventPublisher);
        }

        @Test
        void shouldThrowEmailAlreadyVerifiedExceptionWhenEmailIsAlreadyVerified() {
            userAccount.setEmailVerified(true);

            when(userAccountRepository.findUserByEmail(authenticatedUserEmail)).thenReturn(userAccount);

            EmailAlreadyVerifiedException ex = assertThrows(EmailAlreadyVerifiedException.class, () -> authService.resendVerificationEmail());

            assertEquals("E-mail do usuário já verificado", ex.getMessage());

            // nenhum token é invalidado ou criado e nenhum email é disparado
            verify(userAccountRepository, times(1)).findUserByEmail(authenticatedUserEmail);
            verifyNoInteractions(emailVerificationTokenRepository, eventPublisher);
        }
    }

    @Nested
    class signing {
        private RefreshTokenService.RefreshSession refreshSession;
        private IssuedTokens issuedTokens;
        private LoginRequestDTO loginRequestDTO;

        @BeforeEach
        void setUp() {
            UUID customerId = UUID.randomUUID();

            TenantContext.setCurrentTenant(customerId);

            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    userAccount.getEmail(),
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_UNASSIGNED"))));

            refreshSession = new RefreshTokenService.RefreshSession(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    Instant.now().plus(2, ChronoUnit.HOURS)
            );

            Instant issuedAt = Instant.now();
            issuedTokens = new IssuedTokens(
                    "fake.access.token",
                    issuedAt.plus(15, ChronoUnit.MINUTES),
                    "fake.refresh.token",
                    refreshSession.expiresAt(),
                    issuedAt
            );

            loginRequestDTO = new LoginRequestDTO("meu@gmail.com", "1234567");
        }

        @AfterEach
        void tearDown() {
            SecurityContextHolder.clearContext();
            TenantContext.removeCurrentTenant();
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve retornar o DTO de login com as credenciais válidas")
            void shouldReturnLoginResponseWhenCredentialsAreValid() {
                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(userAccount);
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession)).thenReturn(issuedTokens);

                LoginResponseDTO result = authService.signing(loginRequestDTO);

                assertNotNull(result.email());
                assertTrue(result.authenticated());

                assertEquals(issuedTokens.accessToken(), result.accessToken());
                assertEquals(issuedTokens.refreshToken(), result.refreshToken());
                assertEquals(issuedTokens.accessExpiresAt(), result.expiration());

                verify(userAccountRepository, times(1)).findUserByEmail(loginRequestDTO.email());
                verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
                verify(customerAccessGuard, times(1)).assertActive(getCurrentTenant());
                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession);
            }

            @Test
            @DisplayName("deve normalizar o email antes de autenticar e buscar a conta")
            void shouldNormalizeEmailBeforeAuthenticating() {
                // mesmo email da conta, com espaços e letras maiúsculas
                loginRequestDTO = new LoginRequestDTO("  UsEr@Email.COM ", "1234567");

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession)).thenReturn(issuedTokens);

                LoginResponseDTO result = authService.signing(loginRequestDTO);

                assertEquals("user@email.com", result.email());

                // autentica com o email normalizado e a senha exatamente como foi informada
                verify(authenticationManager, times(1)).authenticate(new UsernamePasswordAuthenticationToken("user@email.com", "1234567"));
                verify(userAccountRepository, times(1)).findUserByEmail("user@email.com");
            }

            @Test
            @DisplayName("deve abrir a sessão e emitir os tokens com as roles da conta e o customerId resolvido")
            void shouldStartSessionAndIssueTokensWithRolesAndCustomerId() {
                // diferente do tenant do contexto, para garantir que o valor usado é o do resolver
                UUID resolvedCustomerId = UUID.randomUUID();

                userAccount.getPermissions().add(new Permissions("ROLE_USER"));

                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(userAccount);
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(resolvedCustomerId);
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), any(), any(), any())).thenReturn(issuedTokens);

                authService.signing(loginRequestDTO);

                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                // tokens emitidos com os dados da conta e a mesma sessão que acabou de ser aberta
                verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), List.of("ROLE_USER"), resolvedCustomerId, refreshSession);
            }

            @Test
            @DisplayName("deve abrir a sessão e emitir os tokens com customer id null quando não houver customerId")
            void shouldIssueTokensWithNullCustomerIdWhenUserHasNoCustomer() {
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);
                userAccount.getPermissions().add(new Permissions("ROLE_UNASSIGNED"));

                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(userAccount);
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(null);
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), any(), any(), any())).thenReturn(issuedTokens);

                authService.signing(loginRequestDTO);

                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), List.of("ROLE_UNASSIGNED"), null, refreshSession);

                // conta sem customer não passa pela verificação de customer ativo
                verifyNoInteractions(customerAccessGuard);
            }

            @Test
            void shouldRecordUserActivityOnLogin() {
                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(userAccount);
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), any(), any(), any())).thenReturn(issuedTokens);

                authService.signing(loginRequestDTO);

                verify(userActivityService, times(1)).recordActivity(userAccount.getId());
            }
        }
        
        @Nested
        class failureCases {

            private static Stream<Arguments> invalidLoginRequestDtoProvider() {
                return Stream.of(
                        Arguments.of(new LoginRequestDTO(null, "1234")),
                        Arguments.of(new LoginRequestDTO("email@teste.com", null)),
                        Arguments.of((LoginRequestDTO) null)
                );
            }

            @ParameterizedTest
            @MethodSource("invalidLoginRequestDtoProvider")
            void shouldThrowBadCredentialsExceptionWhenRequestIsNull(LoginRequestDTO dto) {
                BadCredentialsException ex = assertThrows(BadCredentialsException.class, () -> authService.signing(dto));

                assertEquals("Email ou senha inválidos", ex.getMessage());

                verifyNoInteractions(authenticationManager, userAccountRepository, userProfileResolver, userActivityService, refreshTokenService, jwtTokenProvider);
            }

            @Test
            void shouldThrowBadCredentialsExceptionWhenAuthenticationFails() {
                when(authenticationManager.authenticate(any())).thenThrow(BadCredentialsException.class);

                BadCredentialsException ex = assertThrows(BadCredentialsException.class, () -> authService.signing(loginRequestDTO));

                assertEquals("Email ou senha inválidos. Tente novamente", ex.getMessage());

                verifyNoMoreInteractions(authenticationManager);

                verifyNoInteractions(userAccountRepository, userProfileResolver, userActivityService, refreshTokenService, jwtTokenProvider);
            }

            @Test
            @DisplayName("deve propagar o erro original quando a falha não for de autenticação")
            void shouldPropagateNonAuthenticationExceptionDuringAuthentication() {
                IllegalStateException unexpectedError = new IllegalStateException("falha inesperada");

                when(authenticationManager.authenticate(any())).thenThrow(unexpectedError);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> authService.signing(loginRequestDTO));

                // a mesma exceção, sem ser convertida em BadCredentialsException
                assertSame(unexpectedError, ex);

                verify(authenticationManager, times(1)).authenticate(any());

                verifyNoInteractions(userAccountRepository, userProfileResolver, userActivityService, refreshTokenService, jwtTokenProvider);
            }

            @Test
            @DisplayName("deve propagar a falha interna de autenticação sem tratá-la como credencial inválida")
            void shouldPropagateInternalAuthenticationServiceException() {
                InternalAuthenticationServiceException internalError = new InternalAuthenticationServiceException("banco indisponível");

                when(authenticationManager.authenticate(any())).thenThrow(internalError);

                InternalAuthenticationServiceException ex = assertThrows(InternalAuthenticationServiceException.class, () -> authService.signing(loginRequestDTO));

                assertSame(internalError, ex);

                verify(authenticationManager, times(1)).authenticate(any());

                verifyNoInteractions(userAccountRepository, userProfileResolver, userActivityService, refreshTokenService, jwtTokenProvider);

            }

            @Test
            @DisplayName("deve lançar exception quando o user não for encontrado após autenticação")
            void shouldThrowEntityNotFoundExceptionWhenUserNotFoundAfterAuthentication() {
                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(null);

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> authService.signing(loginRequestDTO));

                assertEquals("Email não encontrado. Tente novamente", ex.getMessage());

                verify(authenticationManager, times(1)).authenticate(any());
                verify(userAccountRepository, times(1)).findUserByEmail(any());

                verifyNoInteractions(userProfileResolver, userActivityService, refreshTokenService, jwtTokenProvider);

            }

            @Test
            @DisplayName("deve bloquear o login quando a conta já estiver anonimizada")
            void shouldThrowAccountAnonymizedExceptionWhenAccountIsAnonymized() {
                Instant anonymizedAt = Instant.now().minus(10, ChronoUnit.DAYS);
                userAccount.setAnonymizedAt(anonymizedAt);

                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(userAccount);

                AccountAnonymizedException ex = assertThrows(AccountAnonymizedException.class, () -> authService.signing(loginRequestDTO));

                assertEquals("A sua conta foi anonimizada pelo sistema em: " + anonymizedAt, ex.getMessage());

                verify(authenticationManager, times(1)).authenticate(any());
                verify(userAccountRepository, times(1)).findUserByEmail(loginRequestDTO.email());

                // nenhuma atividade registrada, sessão aberta ou token emitido
                verifyNoInteractions(userProfileResolver, userActivityService, refreshTokenService, jwtTokenProvider);
            }

            @Test
            @DisplayName("deve bloquear o login quando o customer do usuário estiver inativo")
            void shouldThrowBusinessRuleExceptionWhenCustomerIsInactive() {
                BusinessRuleException customerDeactivated = new BusinessRuleException(BusinessErrorCode.CUSTOMER_DEACTIVATED, Map.of());

                when(userAccountRepository.findUserByEmail(loginRequestDTO.email())).thenReturn(userAccount);
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
                doThrow(customerDeactivated).when(customerAccessGuard).assertActive(getCurrentTenant());

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.signing(loginRequestDTO));

                assertSame(customerDeactivated, ex);

                verify(authenticationManager, times(1)).authenticate(any());
                verify(customerAccessGuard, times(1)).assertActive(getCurrentTenant());

                // nenhuma atividade registrada, sessão aberta ou token emitido
                verifyNoInteractions(userActivityService, refreshTokenService, jwtTokenProvider);
            }
            
        }
    }

    @Nested
    class refreshToken {
        private String token = "fake_jwt_token";
        private RefreshTokenClaims refreshTokenClaims;
        private RefreshTokenService.RefreshSession refreshSession;
        private IssuedTokens issuedTokens;

        @BeforeEach
        void setUp() {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    userAccount.getEmail(),
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_UNASSIGNED"))));

            UUID customerId = UUID.randomUUID();

            TenantContext.setCurrentTenant(customerId);

            refreshTokenClaims = new RefreshTokenClaims(userAccount.getId(), UUID.randomUUID(), UUID.randomUUID());

            refreshSession = new RefreshTokenService.RefreshSession(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    Instant.now().plus(2, ChronoUnit.HOURS)
            );

            Instant issuedAt = Instant.now();
            issuedTokens = new IssuedTokens(
                    "fake.access.token",
                    issuedAt.plus(15, ChronoUnit.MINUTES),
                    "fake.refresh.token",
                    refreshSession.expiresAt(),
                    issuedAt
            );
        }

        @AfterEach
        void tearDown() {
            SecurityContextHolder.clearContext();
            TenantContext.removeCurrentTenant();
        }

        @Test
        @DisplayName("deve realizar a rotação da session e retornar os novos tokens")
        void shouldRotateSessionAndReturnNewTokens() {
            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
            when(refreshTokenService.rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId()))
                    .thenReturn(refreshSession);
            when(jwtTokenProvider.issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession)).thenReturn(issuedTokens);

            RefreshTokenResponseDTO result = authService.refreshToken(token);

            assertNotNull(result);
            assertNotNull(result.expiresAt());

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(userAccountRepository, times(1)).findById(userAccount.getId());
            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
            verify(customerAccessGuard, times(1)).assertActive(getCurrentTenant());
            verify(refreshTokenService, times(1)).rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId());
            verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession);

        }

        @Test
        @DisplayName("deve recarregar as roles do user e o customer id do banco de dados")
        void shouldReloadRolesAndCustomerIdFromDatabase() {
            UUID customerIdFromDatabase = UUID.randomUUID();
            List<String> rolesFromDatabase = List.of("ROLE_STUDENT");
            userAccount.getPermissions().add(new Permissions("ROLE_STUDENT"));

            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(customerIdFromDatabase);
            when(refreshTokenService.rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId()))
                    .thenReturn(refreshSession);
            when(jwtTokenProvider.issueTokens(userAccount.getId(), rolesFromDatabase, customerIdFromDatabase, refreshSession)).thenReturn(issuedTokens);

            RefreshTokenResponseDTO result = authService.refreshToken(token);

            assertNotNull(result);

            verify(userAccountRepository, times(1)).findById(userAccount.getId());
            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);

            // os novos tokens devem carregar as roles e o customerId vindos do banco
            verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), rolesFromDatabase, customerIdFromDatabase, refreshSession);

        }

        @Test
        @DisplayName("deve separar o prefixo Bearer antes de realizar o decoding")
        void shouldStripBearerPrefixBeforeDecoding() {
            String token = "Bearer fake_jwt_token";
            String expectedFormattedToken = "fake_jwt_token";

            when(jwtTokenProvider.decodeRefresh(expectedFormattedToken)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
            when(refreshTokenService.rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId()))
                    .thenReturn(refreshSession);
            when(jwtTokenProvider.issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession)).thenReturn(issuedTokens);

            RefreshTokenResponseDTO result = authService.refreshToken(token);

            assertNotNull(result);

            verify(jwtTokenProvider, times(1)).decodeRefresh(expectedFormattedToken);
            verify(userAccountRepository, times(1)).findById(userAccount.getId());
            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);

            verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), userAccount.getRoles(), getCurrentTenant(), refreshSession);

        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t", "\n"})
        void shouldThrowBadCredentialsExceptionWhenTokenIsNullOrBlank(String token) {
            BadCredentialsException exception = assertThrows(BadCredentialsException.class, () -> authService.refreshToken(token));
            
            assertEquals("Token de refresh não fornecido.", exception.getMessage());
            
            verifyNoInteractions(jwtTokenProvider, userAccountRepository, userProfileResolver, refreshTokenService);
        }

        @Test
        @DisplayName("deve propagar a exception do provider quando o token for inválido ou estiver expirado")
        void shouldPropagateInvalidJwtExceptionWhenTokenIsInvalid() {
            InvalidJwtAuthenticationToken invalidJwtError = new InvalidJwtAuthenticationToken("Token expirado ou inválido");

            when(jwtTokenProvider.decodeRefresh(token)).thenThrow(invalidJwtError);

            InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> authService.refreshToken(token));

            assertSame(invalidJwtError, ex);

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);

            verifyNoMoreInteractions(jwtTokenProvider);
            verifyNoInteractions(userAccountRepository, userProfileResolver, refreshTokenService);
        }

        @Test
        void shouldThrowInvalidRefreshTokenExceptionWhenUserNotFound() {
            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.empty());

            InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> authService.refreshToken(token));

            assertEquals("User não encontrado", ex.getMessage());

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(userAccountRepository, times(1)).findById(refreshTokenClaims.userAccountId());

            verifyNoMoreInteractions(jwtTokenProvider, userAccountRepository);

            verifyNoInteractions(userProfileResolver, refreshTokenService);
        }

        @Test
        void shouldThrowAccountAnonymizedExceptionWhenAccountIsAnonymized() {
            userAccount.setAnonymizedAt(Instant.now().minus(5, ChronoUnit.DAYS));

            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));

            AccountAnonymizedException ex = assertThrows(AccountAnonymizedException.class, () -> authService.refreshToken(token));

            assertEquals("A sua conta foi anonimizada pelo sistema em: " + userAccount.getAnonymizedAt(), ex.getMessage());

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(userAccountRepository, times(1)).findById(refreshTokenClaims.userAccountId());

            verifyNoMoreInteractions(jwtTokenProvider, userAccountRepository);

            verifyNoInteractions(userProfileResolver, refreshTokenService);
        }

        @Test
        @DisplayName("deve bloquear o refresh quando o customer do usuário estiver inativo")
        void shouldThrowBusinessRuleExceptionWhenCustomerIsInactive() {
            BusinessRuleException customerDeactivated = new BusinessRuleException(BusinessErrorCode.CUSTOMER_DEACTIVATED, Map.of());

            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
            doThrow(customerDeactivated).when(customerAccessGuard).assertActive(getCurrentTenant());

            BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.refreshToken(token));

            assertSame(customerDeactivated, ex);

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(customerAccessGuard, times(1)).assertActive(getCurrentTenant());

            // a sessão não é rotacionada e nenhum token novo é emitido
            verifyNoInteractions(refreshTokenService);
            verifyNoMoreInteractions(jwtTokenProvider);
        }

        @Test
        void shouldPropagateInvalidRefreshTokenExceptionWhenRotationFails() {
            InvalidRefreshTokenException rotationError = new InvalidRefreshTokenException("Sessão encerrada");

            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
            when(refreshTokenService.rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId()))
                    .thenThrow(rotationError);

            InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> authService.refreshToken(token));

            assertSame(rotationError, ex);

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(userAccountRepository, times(1)).findById(refreshTokenClaims.userAccountId());
            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
            verify(refreshTokenService, times(1)).rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId());

            // nenhum token novo deve ser emitido quando a rotação falhar
            verifyNoMoreInteractions(jwtTokenProvider);
        }

        @Test
        void shouldPropagateReuseDetectedExceptionWhenTokenIsReused() {
            RefreshTokenReuseDetectedException reuseError = new RefreshTokenReuseDetectedException("Sessão encerrada");

            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            when(userAccountRepository.findById(refreshTokenClaims.userAccountId())).thenReturn(Optional.of(userAccount));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(getCurrentTenant());
            when(refreshTokenService.rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId()))
                    .thenThrow(reuseError);

            // o noRollbackFor do refreshToken depende dele para persistir a revogação da sessão
            RefreshTokenReuseDetectedException ex = assertThrows(RefreshTokenReuseDetectedException.class, () -> authService.refreshToken(token));

            assertSame(reuseError, ex);

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(userAccountRepository, times(1)).findById(refreshTokenClaims.userAccountId());
            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
            verify(refreshTokenService, times(1)).rotate(refreshTokenClaims.jti(), refreshTokenClaims.sessionId(), refreshTokenClaims.userAccountId());

            // nenhum token novo deve ser emitido quando houver reuso
            verifyNoMoreInteractions(jwtTokenProvider);
        }
    }
    
    @Nested
    class logout {
        private String token = "fake_jwt_refresh_token";
        private RefreshTokenClaims refreshTokenClaims;

        @BeforeEach
        void setUp() {
            refreshTokenClaims = new RefreshTokenClaims(userAccount.getId(), UUID.randomUUID(), UUID.randomUUID());

        }

        @Test
        @DisplayName("deve revokar a sessão com a razão do logout quando o refreshtoken é válido")
        void shouldRevokeFamilyWithLogoutReasonWhenTokenIsValid() {
            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);

            authService.logout(token);

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(refreshTokenService, times(1)).revokeFamily(refreshTokenClaims.sessionId(), TokenRevokedReason.LOGOUT);
        
        }

        @Test
        @DisplayName("não deve realizar a rotaçaõd do token no logout")
        void shouldNotRotateTokenOnLogout() {
            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);

            authService.logout(token);

            verify(refreshTokenService, never()).rotate(any(), any(), any());
        }

        @Test
        @DisplayName("deve separar o prefixo Bearer antes de realizar o decoding no logout")
        void shouldStripBearerPrefixBeforeDecodingOnLogout() {
            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);

            authService.logout("Bearer " + token);

            verify(jwtTokenProvider, times(1)).decodeRefresh(token);
            verify(refreshTokenService, times(1)).revokeFamily(refreshTokenClaims.sessionId(), TokenRevokedReason.LOGOUT);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t", "\n"})
        void shouldDoNothingWhenTokenIsNullOrBlank(String token) {
            assertDoesNotThrow(() -> authService.logout(token));

            verifyNoInteractions(jwtTokenProvider, refreshTokenService);
        }

        @Test
        void shouldDoNothingWhenTokenIsInvalidOrExpired() {
            when(jwtTokenProvider.decodeRefresh(token)).thenThrow(InvalidJwtAuthenticationToken.class);

            assertDoesNotThrow(() -> authService.logout(token));

            verifyNoInteractions(refreshTokenService);
        }

        // error case
        @Test
        @DisplayName("garante que o catch só está pegando a exception destinada, e não do tipo runtime")
        void shouldPropagateUnexpectedExceptionWhenRevocationFails() {
            when(jwtTokenProvider.decodeRefresh(token)).thenReturn(refreshTokenClaims);
            doThrow(RuntimeException.class).when(refreshTokenService).revokeFamily(any(), any());

            assertThrows(RuntimeException.class, () -> authService.logout(token));

            verifyNoMoreInteractions(refreshTokenService);
        }
    }

    @Nested
    class passwordRecoveryRequest {
        
        @Test
        void shouldNormalizeEmailWhenChannelIsEmail() {
            String email = "Teste@GMail.com";
            String normalizeEmail = "teste@gmail.com";

            when(passwordRecoveryService.issueCode(normalizeEmail, Channel.EMAIL)).thenReturn("Msg Exemple");

            authService.passwordRecoveryRequest(new PasswordRecoveryRequestDTO(email, Channel.EMAIL));

            verify(passwordRecoveryService, times(1)).issueCode(normalizeEmail, Channel.EMAIL);
        }

        @Test
        void shouldNormalizeTelephoneWhenChannelIsNotEmail() {
            String telephone = "(75) 9 3333-1111";
            String normalizeTelephone = "+5575933331111";

            when(passwordRecoveryService.issueCode(normalizeTelephone, Channel.SMS)).thenReturn("Msg Exemple");

            authService.passwordRecoveryRequest(new PasswordRecoveryRequestDTO(telephone, Channel.SMS));

            verify(passwordRecoveryService, times(1)).issueCode(normalizeTelephone, Channel.SMS);
        }

        @Test
        void shouldKeepCountryCodeWhenTelephoneAlreadyHasIt() {
            String telephone = "+55 (75) 9 3333-1111";
            String normalizeTelephone = "+5575933331111";

            when(passwordRecoveryService.issueCode(normalizeTelephone, Channel.SMS)).thenReturn("Msg Exemple");

            authService.passwordRecoveryRequest(new PasswordRecoveryRequestDTO(telephone, Channel.SMS));

            verify(passwordRecoveryService, times(1)).issueCode(normalizeTelephone, Channel.SMS);
        }

        @Test
        void shouldReturnValueFromRecoveryService() {
            String email = "teste@gmail.com";
            String expectedMessage = "Msg Exemple";

            when(passwordRecoveryService.issueCode(email, Channel.EMAIL)).thenReturn(expectedMessage);

            String result = authService.passwordRecoveryRequest(new PasswordRecoveryRequestDTO(email, Channel.EMAIL));

            assertEquals(expectedMessage, result);
        }
    }

    @Nested
    class passwordRecoveryVerify {

        @Test
        void shouldNormalizeEmailAndPassCodeWhenChannelIsEmail() {
            String email = " Teste@GMail.com ";
            String normalizeEmail = "teste@gmail.com";
            String code = "123456";

            when(passwordRecoveryService.verify(normalizeEmail, Channel.EMAIL, code)).thenReturn(new PasswordRecoveryResponseDTO("fake_reset_token", 10));

            authService.passwordRecoveryVerify(new PasswordRecoveryVerifyDTO(email, Channel.EMAIL, code));

            verify(passwordRecoveryService, times(1)).verify(normalizeEmail, Channel.EMAIL, code);
        }

        @Test
        void shouldNormalizeTelephoneAndPassCodeWhenChannelIsNotEmail() {
            String telephone = "(75) 9 3333-1111";
            String normalizeTelephone = "+5575933331111";
            String code = "123456";

            when(passwordRecoveryService.verify(normalizeTelephone, Channel.SMS, code)).thenReturn(new PasswordRecoveryResponseDTO("fake_reset_token", 10));

            authService.passwordRecoveryVerify(new PasswordRecoveryVerifyDTO(telephone, Channel.SMS, code));

            verify(passwordRecoveryService, times(1)).verify(normalizeTelephone, Channel.SMS, code);
        }

        @Test
        void shouldReturnResponseFromRecoveryService() {
            String email = "teste@gmail.com";
            String code = "123456";
            PasswordRecoveryResponseDTO expectedResponse = new PasswordRecoveryResponseDTO("fake_reset_token", 10);

            when(passwordRecoveryService.verify(email, Channel.EMAIL, code)).thenReturn(expectedResponse);

            PasswordRecoveryResponseDTO result = authService.passwordRecoveryVerify(new PasswordRecoveryVerifyDTO(email, Channel.EMAIL, code));

            assertSame(expectedResponse, result);
        }
    }

    @Nested
    class passwordRecoveryReset {
        private String resetToken = "8392428492084012";

        @Test
        void shouldDelegateResetWhenPasswordsMatch() {
            PasswordRecoveryResetDTO passwordRecoveryResetDTO = new PasswordRecoveryResetDTO(resetToken, "123", "123");

            authService.passwordRecoveryReset(passwordRecoveryResetDTO);

            verify(passwordRecoveryService, times(1)).reset(passwordRecoveryResetDTO);
        }

        @Test
        void shouldThrowBusinessRuleExceptionWhenPasswordsDoNotMatch() {
            PasswordRecoveryResetDTO passwordRecoveryResetDTO = new PasswordRecoveryResetDTO(resetToken, "123", "12345678");

            BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.passwordRecoveryReset(passwordRecoveryResetDTO));
            
            assertEquals("As senhas não são iguais.", ex.getMessage());
            assertEquals(HttpStatus.BAD_REQUEST, ex.getErrorCode().getHttpStatus());
            
            verify(passwordRecoveryService, never()).reset(passwordRecoveryResetDTO);
        }

        @Test
        @DisplayName("deve tratar as senhas como case sensitive (divergentes)")
        void shouldTreatPasswordsAsCaseSensitive() {
            PasswordRecoveryResetDTO passwordRecoveryResetDTO = new PasswordRecoveryResetDTO(resetToken, "senha123", "SENHA123");

            BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.passwordRecoveryReset(passwordRecoveryResetDTO));

            assertEquals("As senhas não são iguais.", ex.getMessage());
            assertEquals(HttpStatus.BAD_REQUEST, ex.getErrorCode().getHttpStatus());

            verify(passwordRecoveryService, never()).reset(passwordRecoveryResetDTO);
        }
    }
}
