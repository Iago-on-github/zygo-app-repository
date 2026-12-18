package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.InvalidRefreshTokenException;
import com.travel_system.backend_app.exceptions.RefreshTokenReuseDetectedException;
import com.travel_system.backend_app.model.RefreshToken;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-01-15T12:00:00Z");

        refreshTokenValidity = Duration.ofSeconds(7200000).getSeconds();
        sessionMaxDuration = Duration.ofDays(7);
        reuseGracePeriod = Duration.ofSeconds(10);

        userAccount = new UserAccount(
                UUID.randomUUID(),
                "teste@gmail.com",
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.STUDENT,
                true,
                null,
                now.minus(30, ChronoUnit.DAYS),
                LocalDate.of(2025, 12, 16),
                now.minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                now.minus(20, ChronoUnit.DAYS)
        );

        refreshToken = new RefreshToken(
                UUID.randomUUID(),
                userAccount.getId(),
                UUID.randomUUID(),
                null,
                now.plus(2, ChronoUnit.HOURS),
                now.plus(sessionMaxDuration),
                now,
                null,
                null,
                null
        );

        refreshTokenService = new RefreshTokenService(
                refreshTokenRepository,
                customerTimeService,
                refreshTokenValidity,
                sessionMaxDuration,
                reuseGracePeriod
        );

    }

    private RefreshTokenService refreshTokenService;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private CustomerTimeService customerTimeService;

    private long refreshTokenValidity;
    private Duration sessionMaxDuration;
    private Duration reuseGracePeriod;

    private UserAccount userAccount;
    private RefreshToken refreshToken;

    private ArgumentCaptor<RefreshToken> refreshTokenArgCaptor = ArgumentCaptor.forClass(RefreshToken.class);

    @Nested 
    class startSession {

        @Test
        @DisplayName("deve revogar as sessões previas antes de criar uma nova")
        void shouldRevokePreviousSessionsBeforeCreatingNewOne() {
            Instant now = Instant.now();
            
            when(customerTimeService.instant()).thenReturn(now);
            when(refreshTokenRepository.revokeAllActiveByUser(userAccount.getId(), TokenRevokedReason.NEW_LOGIN, now)).thenReturn(1);

            refreshTokenService.startSession(userAccount.getId());

            InOrder inOrder = inOrder(refreshTokenRepository);
            inOrder.verify(refreshTokenRepository).revokeAllActiveByUser(userAccount.getId(), TokenRevokedReason.NEW_LOGIN, now);
            inOrder.verify(refreshTokenRepository).save(refreshTokenArgCaptor.capture());

            RefreshToken savedValue = refreshTokenArgCaptor.getValue();
            assertNull(savedValue.getTokenRevokedReason());
            assertNull(savedValue.getRevokedAt());

            verify(customerTimeService, times(1)).instant();
            verify(refreshTokenRepository, times(1)).revokeAllActiveByUser(userAccount.getId(), TokenRevokedReason.NEW_LOGIN, now);
        }

        @Test
        void shouldCreateTokenWithNewFamilyAndExpectedTimestamps() {
            Instant now = Instant.now();

            when(customerTimeService.instant()).thenReturn(now);
            when(refreshTokenRepository.revokeAllActiveByUser(userAccount.getId(), TokenRevokedReason.NEW_LOGIN, now)).thenReturn(1);

            refreshTokenService.startSession(userAccount.getId());

            verify(refreshTokenRepository, times(1)).save(refreshTokenArgCaptor.capture());

            RefreshToken savedValue = refreshTokenArgCaptor.getValue();

            assertNotEquals(refreshToken.getFamilyId(), savedValue.getFamilyId());
            assertEquals(userAccount.getId(), savedValue.getUserAccountId());
            assertEquals(now.plus(2, ChronoUnit.HOURS), savedValue.getExpiresAt());
            assertEquals(now.plus(7, ChronoUnit.DAYS), savedValue.getSessionExpiresAt());

            assertNull(savedValue.getUsedAt());
            assertNull(savedValue.getRevokedAt());
            assertNull(savedValue.getReplacedById());

            verify(customerTimeService, times(1)).instant();
            verify(refreshTokenRepository, times(1)).revokeAllActiveByUser(userAccount.getId(), TokenRevokedReason.NEW_LOGIN, now);
        }

        @Test
        @DisplayName("deve retornar a sessão correta do token salvo")
        void shouldReturnSessionMatchingSavedToken() {
            Instant now = Instant.now();

            when(customerTimeService.instant()).thenReturn(now);

            RefreshTokenService.RefreshSession result = refreshTokenService.startSession(userAccount.getId());

            verify(refreshTokenRepository, times(1)).save(refreshTokenArgCaptor.capture());

            RefreshToken savedValue = refreshTokenArgCaptor.getValue();

            // garante que os ids foram gerados, evitando comparar null com null
            assertNotNull(result.jti());
            assertNotNull(result.familyId());

            assertEquals(savedValue.getId(), result.jti());
            assertEquals(savedValue.getFamilyId(), result.familyId());
            assertEquals(savedValue.getExpiresAt(), result.expiresAt());
        }

        @Test
        @DisplayName("garante que os campos de JTI e FamilyId sejam diferentes a cada sessão")
        void shouldCreateDifferentJtiAndFamilyForEachSession() {
            Instant now = Instant.now();

            when(customerTimeService.instant()).thenReturn(now);

            RefreshTokenService.RefreshSession firstSession = refreshTokenService.startSession(userAccount.getId());
            RefreshTokenService.RefreshSession secondSession = refreshTokenService.startSession(userAccount.getId());

            assertNotEquals(firstSession.jti(), secondSession.jti());
            assertNotEquals(firstSession.familyId(), secondSession.familyId());

            verify(refreshTokenRepository, times(2)).save(any());
        }

        @Test
        @DisplayName("deve limitar a expiração do token ao teto da sessão quando a validade do refresh for maior")
        void shouldCapExpiresAtAtSessionLimitWhenRefreshValidityIsLonger() {
            Instant now = Instant.now();

            // validade do refresh (10 dias) maior que o teto da sessão (7 dias)
            RefreshTokenService serviceWithLongValidity = new RefreshTokenService(
                    refreshTokenRepository,
                    customerTimeService,
                    Duration.ofDays(10).toMillis(),
                    sessionMaxDuration,
                    reuseGracePeriod
            );

            when(customerTimeService.instant()).thenReturn(now);

            RefreshTokenService.RefreshSession result = serviceWithLongValidity.startSession(userAccount.getId());

            verify(refreshTokenRepository, times(1)).save(refreshTokenArgCaptor.capture());

            RefreshToken savedValue = refreshTokenArgCaptor.getValue();

            Instant sessionLimit = now.plus(sessionMaxDuration);

            assertEquals(sessionLimit, savedValue.getSessionExpiresAt());
            assertEquals(sessionLimit, savedValue.getExpiresAt());
            assertEquals(sessionLimit, result.expiresAt());
        }
    }

    @Nested
    class rotate {

        @Nested
        @DisplayName("cenários de sucesso na rotação normal")
        class successNormalRotateCases {
            private final Instant now = Instant.parse("2026-01-15T12:00:00Z");

            @Test
            void shouldCreateSuccessorInSameFamilyAndConsumeCurrentToken() {
                refreshToken.setExpiresAt(now.plus(sessionMaxDuration));

                when(customerTimeService.instant()).thenReturn(now);
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                RefreshTokenService.RefreshSession result = refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId());

                assertNotNull(result);

                assertEquals(now, refreshToken.getUsedAt());
                assertNotNull(refreshToken.getReplacedById());

                verify(refreshTokenRepository, times(1)).save(refreshTokenArgCaptor.capture());
                RefreshToken savedValue = refreshTokenArgCaptor.getValue();

                assertEquals(refreshToken.getFamilyId(), savedValue.getFamilyId());
                assertEquals(refreshToken.getSessionExpiresAt(), savedValue.getSessionExpiresAt());
                assertEquals(now, savedValue.getCreatedAt());
                assertEquals(now.plus(2, ChronoUnit.HOURS), savedValue.getExpiresAt());

                assertNotEquals(refreshToken.getId(), savedValue.getId());

            }

            @Test
            @DisplayName("deve limitar a expiração do sucessor ao teto da sessão quando ela estiver perto do fim")
            void shouldCapSuccessorExpirationAtSessionLimit() {
                // faltam 30 minutos para o fim da sessão, menos que a validade do refresh (2 horas)
                Instant sessionLimit = now.plus(30, ChronoUnit.MINUTES);

                refreshToken.setSessionExpiresAt(sessionLimit);
                refreshToken.setExpiresAt(sessionLimit);

                when(customerTimeService.instant()).thenReturn(now);
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                RefreshTokenService.RefreshSession result = refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId());

                verify(refreshTokenRepository, times(1)).save(refreshTokenArgCaptor.capture());
                RefreshToken savedValue = refreshTokenArgCaptor.getValue();

                // o teto é herdado do token atual, a rotação não pode estender a sessão
                assertEquals(sessionLimit, savedValue.getSessionExpiresAt());
                assertEquals(sessionLimit, savedValue.getExpiresAt());
                assertEquals(sessionLimit, result.expiresAt());
            }

            @Test
            void shouldLoadTokenWithPessimisticLock() {
                refreshToken.setExpiresAt(now.plus(sessionMaxDuration));

                when(customerTimeService.instant()).thenReturn(now);
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                RefreshTokenService.RefreshSession result = refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId());

                assertNotNull(result);

                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verify(refreshTokenRepository, never()).findById(any());

            }

            @Test
            @DisplayName("deve aceitar o token que ainda tem um segundo de validade")
            void shouldAcceptTokenExpiringOneSecondFromNow() {
                refreshToken.setExpiresAt(now.plusSeconds(1));

                when(customerTimeService.instant()).thenReturn(now);
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                RefreshTokenService.RefreshSession result = refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId());

                verify(refreshTokenRepository, times(1)).save(refreshTokenArgCaptor.capture());
                RefreshToken savedValue = refreshTokenArgCaptor.getValue();

                // o token foi consumido e trocado pelo sucessor
                assertEquals(now, refreshToken.getUsedAt());
                assertEquals(savedValue.getId(), refreshToken.getReplacedById());
                assertEquals(savedValue.getId(), result.jti());

                // o sucessor recebe a validade completa, não o segundo restante do token atual
                assertEquals(now.plus(2, ChronoUnit.HOURS), result.expiresAt());
            }
        }

        @Nested
        @DisplayName("cenários de sucesso com a janela de tolerância")
        class successWindowToleranceCases {

            private final Instant now = Instant.parse("2026-01-15T12:00:00Z");

            @Test
            @DisplayName("deve retornar o sucessor existente quando o reuso está dentro da janela de tolerância")
            void shouldReturnExistingSuccessorWhenReusedWithinGracePeriod() {
                // token consumido há 5 segundos, dentro da tolerância de 10 segundos
                Instant usedAt = now.minusSeconds(5);

                RefreshToken successor = new RefreshToken(
                        UUID.randomUUID(),
                        userAccount.getId(),
                        refreshToken.getFamilyId(),
                        null,
                        usedAt.plus(2, ChronoUnit.HOURS),
                        refreshToken.getSessionExpiresAt(),
                        usedAt,
                        null,
                        null,
                        null
                );

                refreshToken.setUsedAt(usedAt);
                refreshToken.setReplacedById(successor.getId());

                when(customerTimeService.instant()).thenReturn(now);
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));
                when(refreshTokenRepository.findById(successor.getId())).thenReturn(Optional.of(successor));

                RefreshTokenService.RefreshSession result = refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId());

                assertEquals(successor.getId(), result.jti());
                assertEquals(successor.getFamilyId(), result.familyId());
                assertEquals(successor.getExpiresAt(), result.expiresAt());

                // o token atual continua com o consumo original
                assertEquals(usedAt, refreshToken.getUsedAt());
                assertEquals(successor.getId(), refreshToken.getReplacedById());

                // nenhum token novo foi criado e a família não foi revogada
                verify(refreshTokenRepository, never()).save(any());
                verify(refreshTokenRepository, never()).revokeFamily(any(), any(), any());
            }

            @Test
            @DisplayName("deve retornar o sucessor no exato limite da janela de tolerância")
            void shouldReturnSuccessorAtExactGracePeriodBoundary() {
                // token com exata tolerância de 10 segundos
                Instant usedAt = now.minusSeconds(reuseGracePeriod.getSeconds());

                RefreshToken successor = new RefreshToken(
                        UUID.randomUUID(),
                        userAccount.getId(),
                        refreshToken.getFamilyId(),
                        null,
                        usedAt.plus(2, ChronoUnit.HOURS),
                        refreshToken.getSessionExpiresAt(),
                        usedAt,
                        null,
                        null,
                        null
                );

                refreshToken.setUsedAt(usedAt);
                refreshToken.setReplacedById(successor.getId());

                when(customerTimeService.instant()).thenReturn(now);
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));
                when(refreshTokenRepository.findById(successor.getId())).thenReturn(Optional.of(successor));

                RefreshTokenService.RefreshSession result = refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId());

                assertEquals(successor.getId(), result.jti());
                assertEquals(successor.getFamilyId(), result.familyId());
                assertEquals(successor.getExpiresAt(), result.expiresAt());

                // o token atual continua com o consumo original
                assertEquals(usedAt, refreshToken.getUsedAt());
                assertEquals(successor.getId(), refreshToken.getReplacedById());

                // nenhum token novo foi criado e a família não foi revogada
                verify(refreshTokenRepository, never()).save(any());
                verify(refreshTokenRepository, never()).revokeFamily(any(), any(), any());
            }
        }

        @Nested
        @DisplayName("cenários de erro para sessões inválidas")
        class failureInvalidSessionCases {
            private final Instant now = Instant.parse("2026-01-15T12:00:00Z");
            private final String expectedErrMsg = "A sessão expirou ou foi encerrada. Realize login novamente para continuar";

            @BeforeEach
            void setUp() {
                when(customerTimeService.instant()).thenReturn(now);
            }

            @Test
            @DisplayName("deve lançar exceção quando o token não for encontrado")
            void shouldThrowWhenTokenNotFound() {
                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.empty());

                InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // nenhum sucessor foi criado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());
                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            void shouldThrowWhenFamilyIdDoesNotMatch() {
                UUID aleatoryFamilyId = UUID.randomUUID();

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), aleatoryFamilyId, userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // nenhum sucessor foi criado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            void shouldThrowWhenUserAccountIdDoesNotMatch() {
                UUID aleatoryUserAccountId = UUID.randomUUID();

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), aleatoryUserAccountId));

                assertEquals(expectedErrMsg, ex.getMessage());

                // nenhum sucessor foi criado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            void shouldThrowWhenTokenIsRevoked() {
                refreshToken.setRevokedAt(Instant.now().minus(5, ChronoUnit.MINUTES));

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // nenhum sucessor foi criado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("cenário que valida a fronteira exata (expiresAt = now)")
            void shouldThrowWhenTokenExpiresExactlyNow() {
                refreshToken.setExpiresAt(now);

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // nenhum sucessor foi criado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("cenário que valida a expiração (expiresAt < now)")
            void shouldThrowWhenTokenIsExpired() {
                // expirado há 5 minutos
                refreshToken.setExpiresAt(now.minus(5, ChronoUnit.MINUTES));

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                InvalidRefreshTokenException ex = assertThrows(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // nenhum sucessor foi criado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("não deve tratar como reuso um token já consumido que também está expirado")
            void shouldNotTreatExpiredUsedTokenAsReuse() {
                // consumido há 1 hora (fora da tolerância) e expirado há 5 minutos
                Instant usedAt = now.minus(1, ChronoUnit.HOURS);

                refreshToken.setUsedAt(usedAt);
                refreshToken.setReplacedById(UUID.randomUUID());
                refreshToken.setExpiresAt(now.minus(5, ChronoUnit.MINUTES));

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                // não aceita a exceção de reuso no lugar da de sessão inválida
                InvalidRefreshTokenException ex = assertThrowsExactly(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // o consumo original foi mantido
                assertEquals(usedAt, refreshToken.getUsedAt());

                // o sucessor não foi consultado e a família não foi revogada
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verifyNoMoreInteractions(refreshTokenRepository);
            }
        }

        @Nested
        @DisplayName("cenários de erro por detecção de reuso do token")
        class failureDetectedReuseCases {
            private final Instant now = Instant.parse("2026-01-15T12:00:00Z");
            private final String expectedErrMsg = "A sessão expirou ou foi encerrada. Realize login novamente para continuar";
            private final UUID replaceTokenId = UUID.randomUUID();

            @BeforeEach
            void setUp() {

                when(customerTimeService.instant()).thenReturn(now);

//                refreshToken.setReplacedById(replaceTokenId);
            }

            @Test
            @DisplayName("deve revogar a sessão quando o token é reutilizado após a janela de tolerância")
            void shouldRevokeFamilyWhenTokenIsReusedAfterGracePeriod() {
                refreshToken.setReplacedById(replaceTokenId);

                // 1 segundo fora da janela tolerável
                refreshToken.setUsedAt(now.minus(reuseGracePeriod).minusSeconds(1));

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                RefreshTokenReuseDetectedException ex = assertThrows(RefreshTokenReuseDetectedException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // a família foi revogada, sem consultar o sucessor nem criar um token novo
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verify(refreshTokenRepository, times(1)).revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.REUSE_DETECTED, now);

                verifyNoMoreInteractions(refreshTokenRepository);

            }

            @Test
            @DisplayName("deve revogar a sessão quando o token é reutilizado dentro da janela de tolerância, mas não há um sucessor")
            void shouldRevokeFamilyWhenReusedWithinGraceButHasNoSuccessor() {
                refreshToken.setReplacedById(null); // sem sucessor

                // no limite exato da janela, ainda dentro da tolerância
                refreshToken.setUsedAt(now.minus(reuseGracePeriod));

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));

                RefreshTokenReuseDetectedException ex = assertThrows(RefreshTokenReuseDetectedException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // a família foi revogada e nenhum token novo foi criado
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());

                verify(refreshTokenRepository, times(1)).revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.REUSE_DETECTED, now);

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("deve revogar a sessão quando o reuso está dentro da janela de tolerância, mas o sucessor já foi consumido")
            void shouldRevokeFamilyWhenReusedWithinGraceButSuccessorAlreadyUsed() {
                // consumido há 5 segundos, dentro da tolerância de 10 segundos
                Instant usedAt = now.minusSeconds(5);

                // sucessor válido e não revogado, inativo apenas por já ter sido consumido
                RefreshToken successor = new RefreshToken(
                        replaceTokenId,
                        userAccount.getId(),
                        refreshToken.getFamilyId(),
                        UUID.randomUUID(),
                        usedAt.plus(2, ChronoUnit.HOURS),
                        refreshToken.getSessionExpiresAt(),
                        usedAt,
                        now.minusSeconds(2),
                        null,
                        null
                );

                refreshToken.setUsedAt(usedAt);
                refreshToken.setReplacedById(replaceTokenId);

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));
                when(refreshTokenRepository.findById(replaceTokenId)).thenReturn(Optional.of(successor));

                RefreshTokenReuseDetectedException ex = assertThrows(RefreshTokenReuseDetectedException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // a família foi revogada e nenhum token novo foi criado
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());
                verify(refreshTokenRepository, times(1)).findById(replaceTokenId);
                verify(refreshTokenRepository, times(1)).revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.REUSE_DETECTED, now);

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("deve revogar a sessão quando o reuso está dentro da janela de tolerância, mas o sucessor está revogado")
            void shouldRevokeFamilyWhenReusedWithinGraceButSuccessorIsRevoked() {
                // consumido há 5 segundos, dentro da tolerância de 10 segundos
                Instant usedAt = now.minusSeconds(5);

                // sucessor válido e não consumido, inativo apenas por estar revogado
                RefreshToken successor = new RefreshToken(
                        replaceTokenId,
                        userAccount.getId(),
                        refreshToken.getFamilyId(),
                        null,
                        usedAt.plus(2, ChronoUnit.HOURS),
                        refreshToken.getSessionExpiresAt(),
                        usedAt,
                        null,
                        TokenRevokedReason.NEW_LOGIN,
                        now.minusSeconds(2)
                );

                refreshToken.setUsedAt(usedAt);
                refreshToken.setReplacedById(replaceTokenId);

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));
                when(refreshTokenRepository.findById(replaceTokenId)).thenReturn(Optional.of(successor));

                RefreshTokenReuseDetectedException ex = assertThrows(RefreshTokenReuseDetectedException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // a família foi revogada e nenhum token novo foi criado
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());
                verify(refreshTokenRepository, times(1)).findById(replaceTokenId);
                verify(refreshTokenRepository, times(1)).revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.REUSE_DETECTED, now);

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("deve revogar a sessão quando o reuso está dentro da janela de tolerância, mas o sucessor está expirado")
            void shouldRevokeFamilyWhenReusedWithinGraceButSuccessorIsExpired() {
                // consumido há 5 segundos, dentro da tolerância de 10 segundos
                Instant usedAt = now.minusSeconds(5);

                // sucessor não consumido e não revogado, inativo apenas por estar expirado
                RefreshToken successor = new RefreshToken(
                        replaceTokenId,
                        userAccount.getId(),
                        refreshToken.getFamilyId(),
                        null,
                        now.minusSeconds(1),
                        refreshToken.getSessionExpiresAt(),
                        usedAt,
                        null,
                        null,
                        null
                );

                refreshToken.setUsedAt(usedAt);
                refreshToken.setReplacedById(replaceTokenId);

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));
                when(refreshTokenRepository.findById(replaceTokenId)).thenReturn(Optional.of(successor));

                RefreshTokenReuseDetectedException ex = assertThrows(RefreshTokenReuseDetectedException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, ex.getMessage());

                // a família foi revogada e nenhum token novo foi criado
                verify(refreshTokenRepository, times(1)).findByIdForUpdate(refreshToken.getId());
                verify(refreshTokenRepository, times(1)).findById(replaceTokenId);
                verify(refreshTokenRepository, times(1)).revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.REUSE_DETECTED, now);

                verifyNoMoreInteractions(refreshTokenRepository);
            }

            @Test
            @DisplayName("deve usar no reuso a mesma mensagem de sessão inválida, sem revelar que o reuso foi detectado")
            void shouldUseSameMessageAsInvalidSessionOnReuse() {
                UUID unknownTokenId = UUID.randomUUID();

                // 1 segundo fora da janela tolerável
                refreshToken.setUsedAt(now.minus(reuseGracePeriod).minusSeconds(1));
                refreshToken.setReplacedById(replaceTokenId);

                when(refreshTokenRepository.findByIdForUpdate(refreshToken.getId())).thenReturn(Optional.of(refreshToken));
                when(refreshTokenRepository.findByIdForUpdate(unknownTokenId)).thenReturn(Optional.empty());

                RefreshTokenReuseDetectedException reuseEx = assertThrows(RefreshTokenReuseDetectedException.class, () -> refreshTokenService.rotate(refreshToken.getId(), refreshToken.getFamilyId(), userAccount.getId()));
                InvalidRefreshTokenException invalidSessionEx = assertThrowsExactly(InvalidRefreshTokenException.class, () -> refreshTokenService.rotate(unknownTokenId, refreshToken.getFamilyId(), userAccount.getId()));

                assertEquals(expectedErrMsg, reuseEx.getMessage());
                assertEquals(invalidSessionEx.getMessage(), reuseEx.getMessage());
            }
        }
    }

    @Nested
    class revokeFamily {
        private final Instant now = Instant.parse("2026-01-15T12:00:00Z");

        @Test
        void shouldRevokeFamilyWithGivenReasonAndCurrentInstant() {
            when(customerTimeService.instant()).thenReturn(now);

            refreshTokenService.revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.LOGOUT);

            verify(refreshTokenRepository, times(1)).revokeFamily(refreshToken.getFamilyId(), TokenRevokedReason.LOGOUT, now);
        }
    }

    @Nested
    class revokeAllForUser {
        private final Instant now = Instant.parse("2026-01-15T12:00:00Z");

        @Test
        void shouldRevokeAllActiveSessionsWithGivenReasonAndCurrentInstant() {
            when(customerTimeService.instant()).thenReturn(now);

            refreshTokenService.revokeAllForUser(userAccount.getId(), TokenRevokedReason.PASSWORD_CHANGED);

            verify(refreshTokenRepository, times(1)).revokeAllActiveByUser(userAccount.getId(), TokenRevokedReason.PASSWORD_CHANGED, now);
        }
    }
}