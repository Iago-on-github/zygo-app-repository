package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.PasswordChangedEvent;
import com.travel_system.backend_app.events.PasswordRecoveryEvent;
import com.travel_system.backend_app.exceptions.BusinessRuleException;
import com.travel_system.backend_app.exceptions.InvalidRecoveryCodeException;
import com.travel_system.backend_app.exceptions.InvalidResetTokenException;
import com.travel_system.backend_app.exceptions.RecoveryRateLimitedException;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.PasswordRecoveryResetDTO;
import com.travel_system.backend_app.model.dtos.security.PasswordRecoveryResponseDTO;
import com.travel_system.backend_app.model.enums.Channel;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.travel_system.backend_app.model.enums.Channel.EMAIL;
import static com.travel_system.backend_app.model.enums.Channel.SMS;
import static com.travel_system.backend_app.service.HmacTokenService.calculateTokenHMAC;
import static com.travel_system.backend_app.service.HmacTokenService.generateRandomSecurityToken;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordRecoveryServiceTest {

    @BeforeEach
    void setUp() {
        userAccount = new UserAccount(
                UUID.randomUUID(),
                normalizeEmailIdentifier,
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.STUDENT,
                true,
                null,
                clock.instant().minus(30, ChronoUnit.DAYS),
                LocalDate.now(clock).minusDays(30),
                clock.instant().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                clock.instant().minus(20, ChronoUnit.DAYS)
        );

    }

    @InjectMocks
    private PasswordRecoveryService passwordRecoveryService;

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private UserAccountService userAccountService;
    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RedisScript<Long> redisScript;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private TransactionTemplate transactionTemplate;

    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC);

    private UserAccount userAccount;

    private String normalizeEmailIdentifier = "teste@gmail.com";
    private String normalizeTelephoneIdentifier = "+5575911112222";

    private final String SECRET_KEY = "secret_key_mock";
    private String hashIdentifier = calculateTokenHMAC(SECRET_KEY, normalizeEmailIdentifier);

    private static final String RECOVERY_LIMIT_KEY = "pwd-recovery:limit:";
    private static final String RECOVERY_CODE_KEY = "pwd-recovery:code:";
    private static final String RESET_TOKEN_KEY = "pwd-recovery:reset:";
    private static final ZoneId RECOVERY_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    private static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(5);

    @Nested
    class issueCode {

        @BeforeEach
        void setUp() {
            ReflectionTestUtils.setField(passwordRecoveryService, "secretKey", SECRET_KEY);
        }

        @Nested
        @DisplayName("cenários de sucesso para contas elegíveis")
        class successEligibleAccountCases {

            @Test
            @DisplayName("deve armazenar o código e publicar o evento quando o email da conta for elegível")
            void shouldStoreCodeAndPublishEventWhenEmailAccountIsEligible() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();
                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(redisTemplate.opsForValue()).thenReturn(valueOperations);
                when(userAccountRepository.findUserByEmail(normalizeEmailIdentifier)).thenReturn(userAccount);

                String result = passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                assertEquals("Se o email inserido estiver correto enviaremos a você um código.", result);

                // captura o evento, único lugar em que o código puro aparece
                ArgumentCaptor<PasswordRecoveryEvent> eventCaptor = ArgumentCaptor.forClass(PasswordRecoveryEvent.class);
                verify(eventPublisher).publishEvent(eventCaptor.capture());

                PasswordRecoveryEvent event = eventCaptor.getValue();
                assertEquals(userAccount.getId(), event.userAccountId());
                assertEquals(EMAIL, event.channel());
                assertEquals(normalizeEmailIdentifier, event.destination());
                assertEquals(CODE_TTL, event.totalCodeTtl());
                assertTrue(event.code().matches("\\d{6}"));

                // o redis deve guardar apenas o hmac do mesmo código enviado no evento
                String expectedValue = userAccount.getId() + "|" + EMAIL.name() + "|" + calculateTokenHMAC(SECRET_KEY, event.code());
                verify(valueOperations).set(codeKey, expectedValue, CODE_TTL);
            }

            @Test
            @DisplayName("nunca deve armazenar o código em texto plano no redis")
            void shouldNeverStorePlainCodeInRedis() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();
                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(redisTemplate.opsForValue()).thenReturn(valueOperations);
                when(userAccountRepository.findUserByEmail(normalizeEmailIdentifier)).thenReturn(userAccount);

                passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                // código puro, que só aparece no evento
                ArgumentCaptor<PasswordRecoveryEvent> eventCaptor = ArgumentCaptor.forClass(PasswordRecoveryEvent.class);
                verify(eventPublisher).publishEvent(eventCaptor.capture());
                String plainCode = eventCaptor.getValue().code();

                // valor que realmente foi gravado no redis
                ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
                verify(valueOperations).set(eq(codeKey), valueCaptor.capture(), eq(CODE_TTL));

                String storedCode = valueCaptor.getValue().split("\\|")[2];

                assertNotEquals(plainCode, storedCode);
                assertEquals(calculateTokenHMAC(SECRET_KEY, plainCode), storedCode);
            }

            @Test
            @DisplayName("deve gerar um código numerico de seis digitos")
            void shouldGenerateSixDigitNumericCode() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(redisTemplate.opsForValue()).thenReturn(valueOperations);
                when(userAccountRepository.findUserByEmail(normalizeEmailIdentifier)).thenReturn(userAccount);

                passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                ArgumentCaptor<PasswordRecoveryEvent> eventCaptor = ArgumentCaptor.forClass(PasswordRecoveryEvent.class);
                verify(eventPublisher).publishEvent(eventCaptor.capture());

                PasswordRecoveryEvent eventCaptorValue = eventCaptor.getValue();

                assertEquals(6, eventCaptorValue.code().length());
                assertTrue(eventCaptorValue.code().matches("^[0-9]+$"));
            }

            @Test
            @DisplayName("deve armazenar o código quando o identificador for SMS e apenas quando o perfil tem telefone")
            void shouldStoreCodeWhenSmsAndExactlyOneProfileHasTelephone() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String telephoneHash = calculateTokenHMAC(SECRET_KEY, normalizeTelephoneIdentifier);
                String limitKey = RECOVERY_LIMIT_KEY + telephoneHash + ":" + now.toLocalDate();
                String codeKey = RECOVERY_CODE_KEY + telephoneHash;

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(redisTemplate.opsForValue()).thenReturn(valueOperations);
                when(userAccountRepository.findUserProfileByTelephone(normalizeTelephoneIdentifier)).thenReturn(List.of(userAccount.getId()));
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                String result = passwordRecoveryService.issueCode(normalizeTelephoneIdentifier, SMS);

                assertEquals("Se o telefone inserido estiver correto enviaremos a você um código.", result);

                // captura o evento, único lugar em que o código puro aparece
                ArgumentCaptor<PasswordRecoveryEvent> eventCaptor = ArgumentCaptor.forClass(PasswordRecoveryEvent.class);
                verify(eventPublisher).publishEvent(eventCaptor.capture());

                PasswordRecoveryEvent event = eventCaptor.getValue();
                assertEquals(userAccount.getId(), event.userAccountId());
                assertEquals(SMS, event.channel());
                assertEquals(normalizeTelephoneIdentifier, event.destination());
                assertEquals(CODE_TTL, event.totalCodeTtl());
                assertTrue(event.code().matches("\\d{6}"));

                // o redis deve guardar apenas o hmac do mesmo código enviado no evento
                String expectedValue = userAccount.getId() + "|" + SMS.name() + "|" + calculateTokenHMAC(SECRET_KEY, event.code());
                verify(valueOperations).set(codeKey, expectedValue, CODE_TTL);
            }
        }

        @Nested
        @DisplayName("cenários de sucesso para contas não elegívels. Retorna apenas a mensagem genérica, não grava nada no redis e não publica evento")
        class successNotEligibleAccountCases {

            @Test
            void shouldNotSendCodeWhenEmailNotFound() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(null);

                String result = passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                assertEquals("Se o email inserido estiver correto enviaremos a você um código.", result);

                verifyNoMoreInteractions(redisTemplate, userAccountRepository);

                verify(valueOperations, never()).set(any(), any());

                verifyNoInteractions(eventPublisher);
            }

            @Test
            void shouldNotSendCodeWhenEmailIsNotVerified() {
                userAccount.setEmailVerified(false);
                userAccount.setEmailVerifiedAt(null);

                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                /*
                * cenário onde o useraccount é retornado mas o filtro de email verificado descarta
                * */
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount); 

                String result = passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                assertEquals("Se o email inserido estiver correto enviaremos a você um código.", result);

                verifyNoMoreInteractions(redisTemplate, userAccountRepository);

                verify(valueOperations, never()).set(any(), any());

                verifyNoInteractions(eventPublisher);
            }

            @Test
            void shouldNotSendCodeWhenNoProfileHasTelephone() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + calculateTokenHMAC(SECRET_KEY, normalizeTelephoneIdentifier) + ":" + now.toLocalDate();

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(userAccountRepository.findUserProfileByTelephone(normalizeTelephoneIdentifier)).thenReturn(List.of());

                String result = passwordRecoveryService.issueCode(normalizeTelephoneIdentifier, SMS);

                assertEquals("Se o telefone inserido estiver correto enviaremos a você um código.", result);

                verifyNoMoreInteractions(redisTemplate, userAccountRepository);

                verify(valueOperations, never()).set(any(), any());
                verify(userAccountRepository, times(1)).findUserProfileByTelephone(normalizeTelephoneIdentifier);

                verify(userAccountRepository, never()).findById(any());

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("não deve enviar o código quando o telefone for encontrado em multiplos perfis")
            void shouldNotSendCodeWhenTelephoneBelongsToMultipleProfiles() {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + calculateTokenHMAC(SECRET_KEY, normalizeTelephoneIdentifier) + ":" + now.toLocalDate();

                List<UUID> moreThanOneProfileList = List.of(UUID.randomUUID(), UUID.randomUUID());

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(userAccountRepository.findUserProfileByTelephone(normalizeTelephoneIdentifier)).thenReturn(moreThanOneProfileList);

                String result = passwordRecoveryService.issueCode(normalizeTelephoneIdentifier, SMS);

                assertEquals("Se o telefone inserido estiver correto enviaremos a você um código.", result);

                verifyNoMoreInteractions(redisTemplate, userAccountRepository);

                verify(valueOperations, never()).set(any(), any());
                verify(userAccountRepository, times(1)).findUserProfileByTelephone(normalizeTelephoneIdentifier);

                verify(userAccountRepository, never()).findById(any());

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("simula o passo a passo correto, mas deve bater no filtro de contas não anonimizadas")
            void shouldNotSendCodeWhenAccountIsAnonymized() {
                userAccount.setAnonymizedAt(Instant.now().minus(5, ChronoUnit.DAYS));

                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + calculateTokenHMAC(SECRET_KEY, normalizeTelephoneIdentifier) + ":" + now.toLocalDate();

                List<UUID> onlyProfileList = List.of(UUID.randomUUID());

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);
                when(userAccountRepository.findUserProfileByTelephone(normalizeTelephoneIdentifier)).thenReturn(onlyProfileList);
                when(userAccountRepository.findById(onlyProfileList.getFirst())).thenReturn(Optional.of(userAccount));

                String result = passwordRecoveryService.issueCode(normalizeTelephoneIdentifier, SMS);

                assertEquals("Se o telefone inserido estiver correto enviaremos a você um código.", result);

                verifyNoMoreInteractions(redisTemplate, userAccountRepository);

                verify(valueOperations, never()).set(any(), any());

                verify(userAccountRepository, times(1)).findUserProfileByTelephone(normalizeTelephoneIdentifier);
                verify(userAccountRepository, times(1)).findById(onlyProfileList.getFirst());

                verifyNoInteractions(eventPublisher);
            }
        }

        @Nested
        @DisplayName("cenários de resposta conta enumeração de contas")
        class successAccountEnumerationPreventionCases {

            private static Stream<Arguments> accountExistsOrNotScenarios() {
                return Stream.of(
                        Arguments.of(true),
                        Arguments.of(false)
                );
            }

            @ParameterizedTest(name = "conta existe: {0}")
            @MethodSource("accountExistsOrNotScenarios")
            @DisplayName("deve retornar a mesma mensagem independente da conta existir ou não")
            void shouldReturnSameMessageWhetherAccountExistsOrNot(boolean accountExists) {
                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + calculateTokenHMAC(SECRET_KEY, normalizeTelephoneIdentifier) + ":" + now.toLocalDate();

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);

                if (accountExists) {
                    // exatamente um perfil com o telefone: o service segue o fluxo completo de envio
                    when(userAccountRepository.findUserProfileByTelephone(normalizeTelephoneIdentifier)).thenReturn(List.of(userAccount.getId()));
                    when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
                } else {
                    when(userAccountRepository.findUserProfileByTelephone(normalizeTelephoneIdentifier)).thenReturn(List.of());
                }

                String result = passwordRecoveryService.issueCode(normalizeTelephoneIdentifier, SMS);

                // a resposta não pode revelar se a conta existe
                assertEquals("Se o telefone inserido estiver correto enviaremos a você um código.", result);

                // garante que cada cenário passou mesmo pelo seu caminho: só publica o evento se a conta existe
                verify(eventPublisher, times(accountExists ? 1 : 0)).publishEvent(any(PasswordRecoveryEvent.class));
            }

            private static Stream<Arguments> channelProvider() {
                return Stream.of(
                        Arguments.of(EMAIL),
                        Arguments.of(SMS)
                );
            }

            @ParameterizedTest
            @MethodSource("channelProvider")
            @DisplayName("deve mencionar o email ou o telefone, de acordo com o Channel informado")
            void shouldMentionEmailOrTelephoneAccordingToChannel(Channel channel) {
                String channelName = channel == EMAIL ? "email" : "telefone";
                String identifierByChannel = normalizeTelephoneIdentifier;

                ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                String limitKey = RECOVERY_LIMIT_KEY + calculateTokenHMAC(SECRET_KEY, identifierByChannel) + ":" + now.toLocalDate();

                if (channel == EMAIL) {
                    limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();
                    identifierByChannel = normalizeEmailIdentifier;

                    when(userAccountRepository.findUserByEmail(normalizeEmailIdentifier)).thenReturn(null);
                } else {
                    when(userAccountRepository.findUserProfileByTelephone(identifierByChannel)).thenReturn(List.of());
                }

                when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any())).thenReturn(0L);

                String result = passwordRecoveryService.issueCode(identifierByChannel, channel);

                assertEquals("Se o " + channelName + " inserido estiver correto enviaremos a você um código.", result);

                verifyNoMoreInteractions(redisTemplate, userAccountRepository);

                verify(valueOperations, never()).set(any(), any());

                if (channel == EMAIL) {
                    verify(userAccountRepository, times(1)).findUserByEmail(identifierByChannel);
                } else {
                    verify(userAccountRepository, times(1)).findUserProfileByTelephone(identifierByChannel);
                    verify(userAccountRepository, never()).findById(any());
                }

                verifyNoInteractions(eventPublisher);

            }
        }

        @Nested
        @DisplayName("cenários onde testa os limites de pedidos")
        class successOrderLimitCases {

            @Nested
            class successCases {

                @Test
                @DisplayName("deve aplicar o rate limiting antes de consultar a conta")
                void shouldApplyRateLimitBeforeLookingUpAccount() {
                    ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                    String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                    when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any()))
                            .thenReturn(60L);

                    RecoveryRateLimitedException ex = assertThrows(RecoveryRateLimitedException.class, () -> passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL));

                    assertEquals("Aguarde alguns minutos para tentar novamente.", ex.getMessage());

                    verifyNoInteractions(userAccountRepository, eventPublisher);

                    verifyNoMoreInteractions(redisTemplate);
                }

                @Test
                @DisplayName("deve contar as requests mesmo quando a conta não existe")
                void shouldCountRequestEvenWhenAccountDoesNotExist() {
                    ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                    String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                    when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any()))
                            .thenReturn(0L);
                    when(userAccountRepository.findUserByEmail(normalizeEmailIdentifier)).thenReturn(null);

                    String result = passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                    assertEquals("Se o email inserido estiver correto enviaremos a você um código.", result);

                    verifyNoInteractions(eventPublisher);

                    verifyNoMoreInteractions(userAccountRepository, redisTemplate);
                }

                @Test
                @DisplayName("deve passar ao script a chave do dia, o horário atual e o ttl até a meia-noite de São Paulo com a margem")
                void shouldPassDailyKeyAndTtlUntilMidnightToScript() {
                    // 12:00 UTC = 09:00 em São Paulo, faltam 15h para a meia-noite
                    String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":2026-01-15";
                    String nowEpochSeconds = String.valueOf(clock.instant().getEpochSecond());
                    String expectedTtl = String.valueOf(Duration.ofHours(15).plusHours(1).getSeconds()); // 15h + 1h de margem

                    when(redisTemplate.execute(any(), anyList(), any(), any())).thenReturn(0L);

                    passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                    verify(redisTemplate).execute(redisScript, List.of(limitKey), nowEpochSeconds, expectedTtl);
                }

                @Test
                @DisplayName("deve usar a data de São Paulo (SP) quando o UTC já está no próximo dia")
                void shouldUseSaoPauloDateWhenUtcIsAlreadyNextDay() {
                    // 01:00 UTC do dia 16 = 22:00 do dia 15 em São Paulo, faltam 2h para a meia-noite
                    Clock nextDayUtcClock = Clock.fixed(Instant.parse("2026-01-16T01:00:00Z"), ZoneOffset.UTC);
                    doReturn(nextDayUtcClock.withZone(RECOVERY_ZONE)).when(clock).withZone(RECOVERY_ZONE);

                    String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":2026-01-15";
                    String nowEpochSeconds = String.valueOf(nextDayUtcClock.instant().getEpochSecond());
                    String expectedTtl = String.valueOf(Duration.ofHours(2).plusHours(1).getSeconds()); // 2h + 1h de margem

                    when(redisTemplate.execute(any(), anyList(), any(), any())).thenReturn(0L);

                    passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL);

                    verify(redisTemplate).execute(redisScript, List.of(limitKey), nowEpochSeconds, expectedTtl);
                }
            }

            @Nested
            class failureCases {

                @Test
                void shouldThrowRecoveryRateLimitedExceptionWhenDailyLimitIsReached() {
                    ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                    String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                    when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any()))
                            .thenReturn(-1L);

                    RecoveryRateLimitedException ex = assertThrows(RecoveryRateLimitedException.class, () -> passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL));

                    assertEquals("Tente novamente amanhã.", ex.getMessage());

                    verifyNoInteractions(userAccountRepository, eventPublisher);

                    verifyNoMoreInteractions(redisTemplate);
                }

                @Test
                @DisplayName("deve lançar exception quando ainda dentro do cooldawn")
                void shouldThrowRecoveryRateLimitedExceptionWhenWithinCooldown() {
                    ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
                    String limitKey = RECOVERY_LIMIT_KEY + hashIdentifier + ":" + now.toLocalDate();

                    when(redisTemplate.execute(eq(redisScript), eq(List.of(limitKey)), any(), any()))
                            .thenReturn(60L);

                    RecoveryRateLimitedException ex = assertThrows(RecoveryRateLimitedException.class, () -> passwordRecoveryService.issueCode(normalizeEmailIdentifier, EMAIL));

                    assertEquals("Aguarde alguns minutos para tentar novamente.", ex.getMessage());

                    verifyNoInteractions(userAccountRepository, eventPublisher);

                    verifyNoMoreInteractions(redisTemplate);
                }
            }
        }
    }

    @Nested
    class verify {

        @BeforeEach
        void setUp() {
            ReflectionTestUtils.setField(passwordRecoveryService, "secretKey", SECRET_KEY);
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        }

        @Nested
        class successCases {

            @Test
            void shouldReturnResetTokenWhenCodeIsValid() {
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                PasswordRecoveryResponseDTO result = passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456");

                assertNotNull(result);
                assertNotNull(result.resetToken());
                assertEquals(RESET_TOKEN_TTL.toMinutes(), result.expiresInMinutes());

                // o token é aleatório, então a chave é montada a partir do token que o service devolveu
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, result.resetToken());
                String valuesExpected = userAccount.getId().toString() + "|" + hashIdentifier;
                verify(valueOperations, times(1)).set(resetKey, valuesExpected, RESET_TOKEN_TTL);

                verify(userAccountRepository, times(1)).findById(userAccount.getId());
                verify(valueOperations, times(1)).getAndDelete(codeKey);
            }

            @Test
            @DisplayName("não deve nunca armazenar o reset token em texto puro")
            void shouldNeverStorePlainResetToken() {
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                PasswordRecoveryResponseDTO result = passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456");

                assertNotNull(result.resetToken());

                ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
                ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);

                verify(valueOperations, times(1)).set(keyCaptor.capture(), valueCaptor.capture(), eq(RESET_TOKEN_TTL));

                String keyValue = keyCaptor.getValue();
                String valueCap = valueCaptor.getValue();

                assertFalse(keyValue.contains(result.resetToken()));
                assertFalse(valueCap.contains(result.resetToken()));
                assertEquals(RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, result.resetToken()), keyCaptor.getValue());
            }

            @Test
            @DisplayName("deve consumir o código enviado pelo usuário e deletar em seguida")
            void shouldConsumeCodeWithGetAndDelete() {
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                PasswordRecoveryResponseDTO result = passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456");

                assertNotNull(result.resetToken());


                verify(valueOperations, times(1)).getAndDelete(codeKey);

                verify(valueOperations).getAndDelete(codeKey);

                // não leu o código sem apagar
                verify(valueOperations, never()).get(any());
            }

            @Test
            @DisplayName("deve validar o código por SMS mesmo quando o email da conta não foi verificado")
            void shouldVerifySmsCodeWithoutCheckingEmailVerification() {
                // pelo canal de email essa conta seria recusada
                userAccount.setEmailVerified(false);
                userAccount.setEmailVerifiedAt(null);

                String telephoneHash = calculateTokenHMAC(SECRET_KEY, normalizeTelephoneIdentifier);
                String codeKey = RECOVERY_CODE_KEY + telephoneHash;
                String redisStoredCodeMock = userAccount.getId() + "|" + "SMS" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                PasswordRecoveryResponseDTO result = passwordRecoveryService.verify(normalizeTelephoneIdentifier, SMS, "123456");

                assertNotNull(result.resetToken());
                assertEquals(RESET_TOKEN_TTL.toMinutes(), result.expiresInMinutes());

                // a sessão de redefinição deve ficar ligada ao hash do telefone
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, result.resetToken());
                String valuesExpected = userAccount.getId() + "|" + telephoneHash;
                verify(valueOperations).set(resetKey, valuesExpected, RESET_TOKEN_TTL);
            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldThrowExceptionWhenCodeNotFoundOrExpired() {
                when(valueOperations.getAndDelete(any())).thenReturn(null);

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456"));
                
                assertEquals("Código inválido ou expirado. Solicite um novo código.", ex.getMessage());
            
                verify(valueOperations, times(1)).getAndDelete(any());
                
                verifyNoMoreInteractions(valueOperations);
                
                verifyNoInteractions(userAccountRepository);
            }

            @Test
            @DisplayName("caso o valor retornado não tenha exatamente 3 partes")
            void shouldThrowExceptionWhenCachedValueIsMalformed() {
                String invalidRedisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456") + "|" + "123";
                
                when(valueOperations.getAndDelete(any())).thenReturn(invalidRedisStoredCodeMock);

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456"));

                assertEquals("Código inválido ou expirado. Solicite um novo código.", ex.getMessage());

                // não pode ser igual a 3
                assertNotEquals(3, invalidRedisStoredCodeMock.split("\\|").length);
                
                verify(valueOperations, times(1)).getAndDelete(any());

                verifyNoMoreInteractions(valueOperations);

                verifyNoInteractions(userAccountRepository);
            }

            @Test
            @DisplayName("se o código for salvo como 'EMAIL', mas a verificação chegar com SMS")
            void shouldThrowExceptionWhenChannelDoesNotMatch() {
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.getAndDelete(any())).thenReturn(redisStoredCodeMock);

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, SMS, "123456"));

                assertEquals("Código inválido ou expirado. Solicite um novo código.", ex.getMessage());

                assertNotEquals("SMS", redisStoredCodeMock.split("\\|")[1]);

                verify(valueOperations, times(1)).getAndDelete(any());

                verifyNoMoreInteractions(valueOperations);

                verifyNoInteractions(userAccountRepository);
            }

            @Test
            @DisplayName("caso a comparação feita via MessageDigest retorne false")
            void shouldThrowExceptionWhenCodeIsWrong() {
                String storedHmacCode = calculateTokenHMAC(SECRET_KEY, "123456");
                String invalidHmacCodevalue = "WRONG_VALUE";

                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + storedHmacCode;

                when(valueOperations.getAndDelete(any())).thenReturn(redisStoredCodeMock);

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, invalidHmacCodevalue));

                assertEquals("Código inválido ou expirado. Solicite um novo código.", ex.getMessage());

                verify(valueOperations, times(1)).getAndDelete(any());

                verifyNoMoreInteractions(valueOperations);

                verifyNoInteractions(userAccountRepository);
            }

            @Test
            @DisplayName("o código deve ser marcado como consumido mesmo caso seja errado")
            void shouldConsumeCodeEvenWhenCodeIsWrong() {
                String correctCode = "123456";
                String wrongCode = "654321";

                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, correctCode);

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock).thenReturn(null);

                assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, wrongCode));

                assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, correctCode));

                verify(valueOperations, times(2)).getAndDelete(codeKey);

                verifyNoMoreInteractions(valueOperations);

                verifyNoInteractions(userAccountRepository);
            }

            @Test
            void shouldThrowWhenUserAccountNotFound() {
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.empty());

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456"));

                assertEquals("Código inválido ou expirado. Solicite um novo código.", ex.getMessage());

                verify(valueOperations, times(1)).getAndDelete(codeKey);
                verify(userAccountRepository, times(1)).findById(userAccount.getId());

                verifyNoMoreInteractions(valueOperations, userAccountRepository);

            }

            @Test
            @DisplayName("deve lançar exceção quando a conta foi anonimizada depois do envio do código")
            void shouldThrowWhenAccountIsAnonymized() {
                Instant anonymizedAt = clock.instant().minus(1, ChronoUnit.MINUTES);
                userAccount.setAnonymizedAt(anonymizedAt);

                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456"));

                assertEquals("A sua conta está anonimizada desde: " + anonymizedAt + ". Não é possível prosseguir", ex.getMessage());

                verify(valueOperations).getAndDelete(codeKey);
                verify(userAccountRepository).findById(userAccount.getId());

                // nenhum reset token foi criado
                verifyNoMoreInteractions(valueOperations);
            }

            @Test
            @DisplayName("deve lançar exceção quando o email deixou de ser verificado depois do envio do código")
            void shouldThrowWhenEmailIsNoLongerVerified() {
                userAccount.setEmailVerified(false);
                userAccount.setEmailVerifiedAt(null);

                String codeKey = RECOVERY_CODE_KEY + hashIdentifier;
                String redisStoredCodeMock = userAccount.getId() + "|" + "EMAIL" + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.getAndDelete(codeKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                InvalidRecoveryCodeException ex = assertThrows(InvalidRecoveryCodeException.class, () -> passwordRecoveryService.verify(normalizeEmailIdentifier, EMAIL, "123456"));

                assertEquals("Código inválido ou expirado. Solicite um novo código.", ex.getMessage());

                verify(valueOperations).getAndDelete(codeKey);
                verify(userAccountRepository).findById(userAccount.getId());

                // nenhum reset token foi criado
                verifyNoMoreInteractions(valueOperations);
            }
        }
    }

    @Nested
    class reset {
        private PasswordRecoveryResetDTO dto;

        @BeforeEach
        void setUp() {
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            ReflectionTestUtils.setField(passwordRecoveryService, "secretKey", SECRET_KEY);

            dto = new PasswordRecoveryResetDTO("reset_mock_token", "123", "123");
        }

        @Nested
        class successCases {

            @Test
            void shouldChangePasswordWhenResetTokenIsValid() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String encodedMockPassword = "encoded_mock_password";

                when(valueOperations.get(resetKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                doAnswer(inv -> {
                    inv.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
                    return null;
                }).when(transactionTemplate).executeWithoutResult(any());
                when(redisTemplate.delete(resetKey)).thenReturn(true);
                when(passwordEncoder.encode(dto.newPassword())).thenReturn(encodedMockPassword);
                when(userAccountRepository.save(userAccount)).thenReturn(userAccount);

                passwordRecoveryService.reset(dto);

                verify(userAccountRepository, times(1)).save(userAccount);

                verify(userAccountRepository, times(1)).findById(userAccount.getId());
                verify(passwordEncoder, times(1)).encode(dto.newPassword());
                verify(userAccountService, times(1)).changePassword(userAccount, encodedMockPassword);

                verify(valueOperations, times(1)).get(any());
                verify(redisTemplate, times(2)).delete((String) any());

                ArgumentCaptor<PasswordChangedEvent> passChangedArgCaptorEvent = ArgumentCaptor.forClass(PasswordChangedEvent.class);

                verify(eventPublisher, times(1)).publishEvent(passChangedArgCaptorEvent.capture());
                PasswordChangedEvent savedEventValue = passChangedArgCaptorEvent.getValue();

                assertEquals(userAccount.getId(), savedEventValue.userAccountId());
                assertEquals(userAccount.getEmail(), savedEventValue.email());
                assertEquals(userAccount.getPasswordChanged(), savedEventValue.passwordChangedAt());
            }

            @Test
            @DisplayName("deve procurar o reset token pelo HMAC")
            void shouldLookUpResetTokenByHmac() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String encodedMockPassword = "encoded_mock_password";

                when(valueOperations.get(resetKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                doAnswer(inv -> {
                    inv.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
                    return null;
                }).when(transactionTemplate).executeWithoutResult(any());
                when(redisTemplate.delete(resetKey)).thenReturn(true);
                when(passwordEncoder.encode(dto.newPassword())).thenReturn(encodedMockPassword);
                when(userAccountRepository.save(userAccount)).thenReturn(userAccount);

                passwordRecoveryService.reset(dto);

                verify(valueOperations, times(1)).get(resetKey);
            }

            @Test
            @DisplayName("deve consumir o reset token antes de modificar a senha")
            void shouldConsumeResetTokenBeforeChangingPassword() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String encodedMockPassword = "encoded_mock_password";

                when(valueOperations.get(resetKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                doAnswer(inv -> {
                    inv.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
                    return null;
                }).when(transactionTemplate).executeWithoutResult(any());
                when(redisTemplate.delete(resetKey)).thenReturn(true);
                when(passwordEncoder.encode(dto.newPassword())).thenReturn(encodedMockPassword);
                when(userAccountRepository.save(userAccount)).thenReturn(userAccount);

                passwordRecoveryService.reset(dto);

                InOrder inOrder = inOrder(redisTemplate, userAccountService);

                inOrder.verify(redisTemplate).delete(resetKey);
                inOrder.verify(userAccountService).changePassword(userAccount, encodedMockPassword);
            }

            @Test
            @DisplayName("garante que a chamada o service para troca de senha é feita dentro do labda do executeWithoutResult")
            void shouldChangePasswordInsideTransaction() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");
                String encodedMockPassword = "encoded_mock_password";

                when(valueOperations.get(resetKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(redisTemplate.delete(resetKey)).thenReturn(true);
                when(passwordEncoder.encode(dto.newPassword())).thenReturn(encodedMockPassword);
                when(userAccountRepository.save(userAccount)).thenReturn(userAccount);

                passwordRecoveryService.reset(dto);

                ArgumentCaptor<Consumer<TransactionStatus>> transactionCaptor = ArgumentCaptor.forClass(Consumer.class);

                // callback ainda sem ter rodadado não deve mudar nada
                verify(transactionTemplate).executeWithoutResult(transactionCaptor.capture());
                verifyNoInteractions(userAccountService, eventPublisher);

                // executa dentro da transação
                transactionCaptor.getValue().accept(mock(TransactionStatus.class));
                verify(userAccountService).changePassword(userAccount, encodedMockPassword);
                verify(userAccountRepository).save(userAccount);
                verify(eventPublisher).publishEvent(any(PasswordChangedEvent.class));
            }

        }

        @Nested
        class failureCases {
            private String expectedErrMsg = "Sessão de redefinição inválida ou expirada. Inicie a recuperação novamente.";

            @Test
            void shouldThrowInvalidResetTokenExceptionWhenTokenNotFound() {
                when(valueOperations.get(any())).thenReturn(null);

                InvalidResetTokenException ex = assertThrows(InvalidResetTokenException.class, () -> passwordRecoveryService.reset(dto));

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(valueOperations);

                verifyNoInteractions(userAccountRepository, userAccountService, eventPublisher, transactionTemplate);
            }

            @Test
            @DisplayName("deve lançar exception caso o cache retornado pelo redis não atenda ao formato exigido")
            void shouldThrowInvalidResetTokenExceptionWhenCachedValueIsMalformed() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String invalidRedisStoredCodeMock = userAccount.getId() + "|" + "EMAIL |" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.get(resetKey)).thenReturn(invalidRedisStoredCodeMock);

                InvalidResetTokenException ex = assertThrows(InvalidResetTokenException.class, () -> passwordRecoveryService.reset(dto));

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(valueOperations);

                verifyNoInteractions(userAccountRepository, userAccountService, eventPublisher, transactionTemplate);
            }

            @Test
            void shouldThrowInvalidResetTokenExceptionWhenUserAccountNotFound() {
                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.get(any())).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.empty());

                InvalidResetTokenException ex = assertThrows(InvalidResetTokenException.class, () -> passwordRecoveryService.reset(dto));
                
                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(valueOperations, userAccountRepository);

                verifyNoInteractions(userAccountService, eventPublisher, transactionTemplate);
            }

            @Test
            void shouldThrowInvalidResetTokenExceptionWhenAccountIsAnonymized() {
                userAccount.setAnonymizedAt(Instant.now().minus(5, ChronoUnit.DAYS));

                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.get(any())).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                InvalidResetTokenException ex = assertThrows(InvalidResetTokenException.class, () -> passwordRecoveryService.reset(dto));

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(valueOperations, userAccountRepository);

                verifyNoInteractions(userAccountService, eventPublisher, transactionTemplate);
            }

            @Test
            @DisplayName("garante a senha atual não seja igual a senha antiga")
            void shouldThrowBusinessRuleExceptionWhenNewPasswordEqualsCurrent() {
                userAccount.setPassword("123");

                String redisStoredCodeMock = userAccount.getId() + "|" + calculateTokenHMAC(SECRET_KEY, "123456");

                when(valueOperations.get(any())).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(passwordEncoder.matches(dto.newPassword(), userAccount.getPassword())).thenReturn(true);

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> passwordRecoveryService.reset(dto));

                assertEquals("A nova senha não pode ser igual a senha antiga.", ex.getMessage());
                assertEquals(HttpStatus.BAD_REQUEST, ex.getErrorCode().getHttpStatus());

                verifyNoMoreInteractions(valueOperations, userAccountRepository);

                verifyNoInteractions(userAccountService, eventPublisher, transactionTemplate);
            }

            @Test
            @DisplayName("garante que é lançada exception quando o token já foi consumido")
            void shouldThrowInvalidResetTokenExceptionWhenTokenWasAlreadyConsumed() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String redisStoredCodeMock = userAccount.getId() + "|" + hashIdentifier;

                when(valueOperations.get(resetKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                // outra requisição apagou o token entre o get e o delete
                when(redisTemplate.delete(resetKey)).thenReturn(false);

                InvalidResetTokenException ex = assertThrows(InvalidResetTokenException.class, () -> passwordRecoveryService.reset(dto));

                assertEquals(expectedErrMsg, ex.getMessage());

                verify(redisTemplate).delete(resetKey);
                verify(passwordEncoder, never()).encode(any());

                verifyNoMoreInteractions(valueOperations, userAccountRepository);

                verifyNoInteractions(userAccountService, eventPublisher, transactionTemplate);
            }

            @Test
            void shouldThrowInvalidResetTokenExceptionWhenDeleteReturnsNull() {
                String resetKey = RESET_TOKEN_KEY + calculateTokenHMAC(SECRET_KEY, dto.resetToken());

                String redisStoredCodeMock = userAccount.getId() + "|" + hashIdentifier;

                when(valueOperations.get(resetKey)).thenReturn(redisStoredCodeMock);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                // sem a confirmação do redis, o token não pode ser considerado consumido
                when(redisTemplate.delete(resetKey)).thenReturn(null);

                InvalidResetTokenException ex = assertThrows(InvalidResetTokenException.class, () -> passwordRecoveryService.reset(dto));

                assertEquals(expectedErrMsg, ex.getMessage());

                verify(redisTemplate).delete(resetKey);
                verify(passwordEncoder, never()).encode(any());

                verifyNoMoreInteractions(valueOperations, userAccountRepository);

                verifyNoInteractions(userAccountService, eventPublisher, transactionTemplate);
            }
        }


    }

}