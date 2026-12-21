package com.travel_system.backend_app.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.travel_system.backend_app.exceptions.InvalidJwtAuthenticationToken;
import com.travel_system.backend_app.security.dto.AccessTokenClaims;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import com.travel_system.backend_app.security.dto.RefreshTokenClaims;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Null;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtTokenProviderTest {

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider(customerTimeService);

        ReflectionTestUtils.setField(provider, "secret", SECRET);
        ReflectionTestUtils.setField(provider, "accessTokenValidity", ACCESS_TOKEN_VALIDITY);
        ReflectionTestUtils.setField(provider, "issuer", ISSUER);
        ReflectionTestUtils.invokeMethod(provider, "init");
    }

    private JwtTokenProvider provider;

    @Mock
    private CustomerTimeService customerTimeService;

    private final String SECRET = "jwt_secret_mock_with_at_least_32_bytes";
    private final long ACCESS_TOKEN_VALIDITY = Duration.ofMinutes(15).toMillis();
    private final String ISSUER = "issuer_api_mock";

    private Algorithm algorithm = null;

    @Nested
    class init {

        @Nested
        class successCases {
            Instant now = Instant.now();

            @BeforeEach
            void setUp() {
                when(customerTimeService.instant()).thenReturn(now);
            }

            @Test
            @DisplayName("deve inicializar o algoritmo e os verificadores quando a configuração é válida")
            void shouldInitializeWhenConfigurationIsValid() {
                UUID userAccountId = UUID.randomUUID();
                RefreshTokenService.RefreshSession session = new RefreshTokenService.RefreshSession(UUID.randomUUID(), UUID.randomUUID(), now.plus(2, ChronoUnit.HOURS));

                assertDoesNotThrow(() -> provider.init());

                IssuedTokens tokens = provider.issueTokens(userAccountId, List.of("ROLE_STUDENT"), UUID.randomUUID(), session);

                // garante que o token foi assinado com o secret e o issuer configurados
                algorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));
                JWTVerifier verifier = JWT.require(algorithm).withIssuer(ISSUER).build();

                assertDoesNotThrow(() -> verifier.verify(tokens.accessToken()));
                assertDoesNotThrow(() -> verifier.verify(tokens.refreshToken()));

                // cada verificador do provider aceita o seu tipo de token
                assertEquals(userAccountId, provider.decodeAccess(tokens.accessToken()).userAccountId());
                assertEquals(session.jti(), provider.decodeRefresh(tokens.refreshToken()).jti());
            }

            @Test
            @DisplayName("deve aceitar a secret com exatamente o mínimo de bytes tolerável")
            void shouldAcceptSecretWithExactlyMinimumBytes() {
                UUID userAccountId = UUID.randomUUID();
                RefreshTokenService.RefreshSession session = new RefreshTokenService.RefreshSession(UUID.randomUUID(), UUID.randomUUID(), now.plus(2, ChronoUnit.HOURS));

                String secretWithExactly32Bytes = "jwt_secret_with_exactly_32_bytes";

                ReflectionTestUtils.setField(provider, "secret", secretWithExactly32Bytes);

                assertDoesNotThrow(() -> provider.init());

                IssuedTokens tokens = provider.issueTokens(userAccountId, List.of("DRIVER_ROLE"), UUID.randomUUID(), session);

                // garante que o token foi assinado com o secret e o issuer configurados
                algorithm = Algorithm.HMAC256(secretWithExactly32Bytes.getBytes(StandardCharsets.UTF_8));
                JWTVerifier verifier = JWT.require(algorithm).withIssuer(ISSUER).build();

                assertDoesNotThrow(() -> verifier.verify(tokens.accessToken()));
                assertDoesNotThrow(() -> verifier.verify(tokens.refreshToken()));

                // cada verificador do provider aceita o seu tipo de token
                assertEquals(userAccountId, provider.decodeAccess(tokens.accessToken()).userAccountId());
                assertEquals(session.jti(), provider.decodeRefresh(tokens.refreshToken()).jti());
            }

            @Test
            @DisplayName("deve aceitar uma secret com caracteres especiais (que são contados como 2 bytes)")
            void shouldCountSecretLengthInBytesNotCharacters() {
                UUID userAccountId = UUID.randomUUID();
                RefreshTokenService.RefreshSession session = new RefreshTokenService.RefreshSession(UUID.randomUUID(), UUID.randomUUID(), now.plus(2, ChronoUnit.HOURS));

                /*
                * caracteres especiais são contados como 2 bytes
                * 1 c = 1 bytes
                * 1 ç = 2 bytes
                * */
                String secretWithExactly32Bytes = "çççççççççççççççç";

                ReflectionTestUtils.setField(provider, "secret", secretWithExactly32Bytes);

                assertDoesNotThrow(() -> provider.init());

                IssuedTokens tokens = provider.issueTokens(userAccountId, List.of("DRIVER_ROLE"), UUID.randomUUID(), session);

                // garante que o token foi assinado com o secret e o issuer configurados
                algorithm = Algorithm.HMAC256(secretWithExactly32Bytes.getBytes(StandardCharsets.UTF_8));
                JWTVerifier verifier = JWT.require(algorithm).withIssuer(ISSUER).build();

                assertDoesNotThrow(() -> verifier.verify(tokens.accessToken()));
                assertDoesNotThrow(() -> verifier.verify(tokens.refreshToken()));

                // cada verificador do provider aceita o seu tipo de token
                assertEquals(userAccountId, provider.decodeAccess(tokens.accessToken()).userAccountId());
                assertEquals(session.jti(), provider.decodeRefresh(tokens.refreshToken()).jti());
            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldThrowWhenSecretIsNull() {
                ReflectionTestUtils.setField(provider, "secret", null);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.init());

                assertEquals("secret null ou curta demais", ex.getMessage());
            }

            @Test
            void shouldThrowWhenSecretHasLessThanMinimumBytes() {
                String secretWithExactly31Bytes = "jwt_secret_with_exactly_31_byte";

                ReflectionTestUtils.setField(provider, "secret", secretWithExactly31Bytes);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.init());

                assertEquals("secret null ou curta demais", ex.getMessage());
            }

            @ParameterizedTest
            @NullAndEmptySource
            void shouldThrowWhenIssuerIsNullOrBlank(String invalidIssuer) {
                ReflectionTestUtils.setField(provider, "issuer", invalidIssuer);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.init());

                assertEquals("issuer nulo ou vazio", ex.getMessage());
            }

            @ParameterizedTest
            @ValueSource(longs = {0, -1})
            void shouldThrowWhenAccessTokenValidityIsNotPositive(long invalidAccessTokenValidity) {
                ReflectionTestUtils.setField(provider, "accessTokenValidity", invalidAccessTokenValidity);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.init());

                assertEquals("jwt.access-token-length deve ser maior que zero", ex.getMessage());
            }
        }

    }

    @Nested
    class issueTokens {
        Instant now = Instant.now();
        UUID userAccountId;
        UUID customerId;
        List<String> ROLES = List.of("ROLE_USER");
        RefreshTokenService.RefreshSession session;

        @BeforeEach
        void setUp() {
            userAccountId = UUID.randomUUID();
            customerId = UUID.randomUUID();

            when(customerTimeService.instant()).thenReturn(now);

            session = new RefreshTokenService.RefreshSession(UUID.randomUUID(), UUID.randomUUID(), now.plus(2, ChronoUnit.HOURS));
        }
        @Nested
        class successCases {

            @Test
            @DisplayName("deve emitir o access token com todas as claims esperadas")
            void shouldIssueAccessTokenWithExpectedClaims() {
                IssuedTokens result = provider.issueTokens(userAccountId, ROLES, customerId, session);

                // lê o token direto, sem depender do decodeAccess do provider
                DecodedJWT accessToken = JWT.decode(result.accessToken());

                assertEquals(userAccountId.toString(), accessToken.getSubject());
                assertEquals(ISSUER, accessToken.getIssuer());
                assertEquals("access", accessToken.getClaim("token_type").asString());
                assertEquals(session.familyId().toString(), accessToken.getClaim("familyId").asString());
                assertEquals(ROLES, accessToken.getClaim("roles").asList(String.class));
                assertEquals(customerId.toString(), accessToken.getClaim("customerId").asString());

                // o jti pertence apenas ao refresh token
                assertNull(accessToken.getId());

                Instant expectedExpiresAt = now.plusMillis(ACCESS_TOKEN_VALIDITY);

                // as datas do jwt são gravadas em segundos, sem os milissegundos
                assertEquals(now.truncatedTo(ChronoUnit.SECONDS), accessToken.getIssuedAtAsInstant());
                assertEquals(expectedExpiresAt.truncatedTo(ChronoUnit.SECONDS), accessToken.getExpiresAtAsInstant());

                assertEquals(now, result.issuedAt());
                assertEquals(expectedExpiresAt, result.accessExpiresAt());
            }

            @Test
            @DisplayName("deve emitir o refresh token com as claims minimas exigidas")
            void shouldIssueRefreshTokenWithMinimalClaims() {
                IssuedTokens result = provider.issueTokens(userAccountId, ROLES, customerId, session);

                DecodedJWT refreshToken = JWT.decode(result.refreshToken());

                assertEquals(userAccountId.toString(), refreshToken.getSubject());
                assertEquals(session.jti().toString(), refreshToken.getId());
                assertEquals(ISSUER, refreshToken.getIssuer());
                assertEquals("refresh", refreshToken.getClaim("token_type").asString());
                assertEquals(session.familyId().toString(), refreshToken.getClaim("familyId").asString());

                // roles e customerId são recarregados do banco no refresh, não vão no token
                assertTrue(refreshToken.getClaim("roles").isMissing());
                assertTrue(refreshToken.getClaim("customerId").isMissing());

                // o refresh expira junto com a sessão, não com a validade do access token
                assertEquals(now.truncatedTo(ChronoUnit.SECONDS), refreshToken.getIssuedAtAsInstant());
                assertEquals(session.expiresAt().truncatedTo(ChronoUnit.SECONDS), refreshToken.getExpiresAtAsInstant());

                assertEquals(now, result.issuedAt());
                assertEquals(session.expiresAt(), result.refreshExpiresAt());
            }

            @Test
            @DisplayName("deve retornar as datas de emissão e expiração esperadas para os dois tokens")
            void shouldReturnIssuedTokensWithExpectedTimestamps() {
                IssuedTokens result = provider.issueTokens(userAccountId, ROLES, customerId, session);

                assertEquals(now, result.issuedAt());
                assertEquals(now.plusMillis(ACCESS_TOKEN_VALIDITY), result.accessExpiresAt());
                assertEquals(session.expiresAt(), result.refreshExpiresAt());

                DecodedJWT accessToken = JWT.decode(result.accessToken());
                DecodedJWT refreshToken = JWT.decode(result.refreshToken());

                // as datas retornadas são as mesmas gravadas em cada token (em segundos)
                assertEquals(result.issuedAt().truncatedTo(ChronoUnit.SECONDS), accessToken.getIssuedAtAsInstant());
                assertEquals(result.issuedAt().truncatedTo(ChronoUnit.SECONDS), refreshToken.getIssuedAtAsInstant());
                assertEquals(result.accessExpiresAt().truncatedTo(ChronoUnit.SECONDS), accessToken.getExpiresAtAsInstant());
                assertEquals(result.refreshExpiresAt().truncatedTo(ChronoUnit.SECONDS), refreshToken.getExpiresAtAsInstant());

                // o relógio é lido uma única vez, os dois tokens partem do mesmo instante
                verify(customerTimeService, times(1)).instant();
            }

            @Test
            void shouldUseSameIssuedAtForBothTokens() {
                IssuedTokens result = provider.issueTokens(userAccountId, ROLES, customerId, session);

                DecodedJWT accessToken = JWT.decode(result.accessToken());
                DecodedJWT refreshToken = JWT.decode(result.refreshToken());

                assertNotNull(accessToken.getIssuedAt());
                assertNotNull(refreshToken.getIssuedAt());

                assertEquals(now.truncatedTo(ChronoUnit.SECONDS), accessToken.getIssuedAtAsInstant());
                assertEquals(now.truncatedTo(ChronoUnit.SECONDS), refreshToken.getIssuedAtAsInstant());

            }

            @Test
            void shouldOmitCustomerIdForUnassignedUser() {
                IssuedTokens result = provider.issueTokens(userAccountId, List.of("ROLE_UNASSIGNED"), null, session);

                DecodedJWT accessToken = JWT.decode(result.accessToken());

                assertTrue(accessToken.getClaim("customerId").isMissing());
            }

            @Test
            void shouldOmitCustomerIdForPlatformAdmin() {
                IssuedTokens result = provider.issueTokens(userAccountId, List.of("ROLE_PLATFORM_ADMIN"), customerId, session);

                DecodedJWT accessToken = JWT.decode(result.accessToken());

                assertTrue(accessToken.getClaim("customerId").isMissing());
            }

            @Test
            @DisplayName("deve omitir o customerId mesmo se ele for informado, caso o user seja do tipo Unassigned")
            void shouldOmitCustomerIdEvenWhenProvidedForNoCustomerRole() {
                IssuedTokens result = provider.issueTokens(userAccountId, List.of("ROLE_UNASSIGNED"), customerId, session);

                DecodedJWT accessToken = JWT.decode(result.accessToken());

                assertTrue(accessToken.getClaim("customerId").isMissing());
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o customerId não for informado, mas o tipo de usuário requer um customerId obrigatoriamente")
            void shouldThrowIllegalStateExceptionWhenCustomerRoleHasNoCustomerId() {
                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.issueTokens(userAccountId, List.of("ROLE_USER"), null, session));
                
                assertEquals("Usuário sem customer vinculado", ex.getMessage());
            }

            @Test
            @DisplayName("deve exigir o customerId quando o usuário não possui nenhuma role")
            void shouldThrowIllegalStateExceptionWhenRolesAreEmptyAndCustomerIdIsNull() {
                // sem roles, o usuário não está entre as exceções que dispensam o customerId
                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> provider.issueTokens(userAccountId, List.of(), null, session));

                assertEquals("Usuário sem customer vinculado", ex.getMessage());
            }
        }
    }

    @Nested
    class resolveToken {
        String expectedTokenWithoutPrefix = "73jsandasd1231%%3n23qsdasd";
        HttpServletRequest request = mock(HttpServletRequest.class);

        @Test
        void shouldReturnTokenWithoutBearerPrefix() {
            when(request.getHeader("Authorization")).thenReturn("Bearer " + expectedTokenWithoutPrefix);

            String result = provider.resolveToken(request);

            assertFalse(result.contains("Bearer"));
        }

        @Test
        void shouldReturnNullWhenAuthorizationHeaderIsMissing() {
            String result = provider.resolveToken(request);

            assertNull(result);
        }

        @Test
        void shouldReturnNullWhenHeaderIsNotBearer() {
            when(request.getHeader("Authorization")).thenReturn("Basic abc " + expectedTokenWithoutPrefix);

            String result = provider.resolveToken(request);

            assertNull(result);
        }

        @Test
        void shouldReturnNullWhenPrefixHasDifferentCase() {
            when(request.getHeader("Authorization")).thenReturn("bearer abc " + expectedTokenWithoutPrefix);

            String result = provider.resolveToken(request);

            assertNull(result);
        }

        @Test
        void shouldReturnEmptyStringWhenHeaderHasOnlyPrefix() {
            when(request.getHeader("Authorization")).thenReturn("Bearer ");

            String result = provider.resolveToken(request);

            assertTrue(result.isBlank());
        }
    }
    
    @Nested
    class decodeAccess {

        @Test
        @DisplayName("deve extrair todas as claims de um access token válido")
        void shouldDecodeAllClaimsFromValidAccessToken() {
            Instant now = Instant.now();
            UUID userAccountId = UUID.randomUUID();
            UUID customerId = UUID.randomUUID();
            UUID familyId = UUID.randomUUID();
            List<String> roles = List.of("ROLE_USER", "ROLE_DRIVER");

            // token montado à mão, sem depender do issueTokens do provider
            String token = JWT.create()
                    .withSubject(userAccountId.toString())
                    .withIssuer(ISSUER)
                    .withIssuedAt(now)
                    .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                    .withClaim("token_type", "access")
                    .withClaim("familyId", familyId.toString())
                    .withClaim("roles", roles)
                    .withClaim("customerId", customerId.toString())
                    .sign(Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8)));

            AccessTokenClaims result = provider.decodeAccess(token);

            assertEquals(userAccountId, result.userAccountId());
            assertEquals(roles, result.roles());
            assertEquals(customerId, result.customerId());
            assertEquals(familyId, result.sessionId());

            // as datas do jwt são gravadas em segundos, sem os milissegundos
            assertEquals(now.truncatedTo(ChronoUnit.SECONDS), result.issuedAt());
        }

        @Test
        @DisplayName("deve retornar o customerId nulo quando o token não possui essa claim")
        void shouldReturnNullCustomerIdWhenClaimIsMissing() {
            Instant now = Instant.now();
            UUID userAccountId = UUID.randomUUID();
            UUID familyId = UUID.randomUUID();
            List<String> roles = List.of("ROLE_UNASSIGNED");

            // token sem a claim customerId
            String token = JWT.create()
                    .withSubject(userAccountId.toString())
                    .withIssuer(ISSUER)
                    .withIssuedAt(now)
                    .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                    .withClaim("token_type", "access")
                    .withClaim("familyId", familyId.toString())
                    .withClaim("roles", roles)
                    .sign(Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8)));

            AccessTokenClaims result = provider.decodeAccess(token);

            assertNull(result.customerId());

            // a ausência do customerId não afeta as demais claims
            assertEquals(userAccountId, result.userAccountId());
            assertEquals(roles, result.roles());
            assertEquals(familyId, result.sessionId());
        }
        
        @Nested
        class failureCases {

            @ParameterizedTest
            @NullAndEmptySource
            void shouldThrowWhenTokenIsNullOrBlank(String invalidToken) {
                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(invalidToken));

                assertEquals("Token inválido", ex.getMessage());
            }

            @Test
            void shouldThrowWhenTokenIsMalformed() {
                String invalidToken = "abd.deff";

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(invalidToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            void shouldRejectRefreshTokenUsedAsAccessToken() {
                Instant now = Instant.now();
                UUID userAccountId = UUID.randomUUID();
                UUID familyId = UUID.randomUUID();
                List<String> roles = List.of("ROLE_USER", "ROLE_DRIVER");

                // token montado à mão, sem depender do issueTokens do provider
                String refreshToken = JWT.create()
                        .withSubject(userAccountId.toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plus(2, ChronoUnit.HOURS))
                        .withClaim("token_type", "refresh")
                        .withClaim("familyId", familyId.toString())
                        .withClaim("roles", roles)
                        .sign(Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8)));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(refreshToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token assinado com uma secret diferente da configurada")
            void shouldThrowWhenSignedWithDifferentSecret() {
                Instant now = Instant.now();
                String differentSecret = "another_jwt_secret_with_at_least_32_bytes";

                // todas as claims são válidas, apenas a assinatura muda
                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                String validToken = builder.sign(Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8)));
                String forgedToken = builder.sign(Algorithm.HMAC256(differentSecret.getBytes(StandardCharsets.UTF_8)));

                // com a secret correta o mesmo conteúdo é aceito, então a rejeição vem só da assinatura
                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(forgedToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token emitido por um issuer diferente do configurado")
            void shouldThrowWhenIssuerIsDifferent() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                // mesmo conteúdo e mesma assinatura, apenas o issuer muda
                String validToken = builder.withIssuer(ISSUER).sign(signAlgorithm);
                String differentIssuerToken = builder.withIssuer("another_issuer").sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(differentIssuerToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token expirado")
            void shouldThrowWhenTokenIsExpired() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now.minus(1, ChronoUnit.HOURS))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                // mesmo conteúdo e mesma assinatura, apenas a expiração muda
                String validToken = builder.withExpiresAt(now.plus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);
                String expiredToken = builder.withExpiresAt(now.minus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(expiredToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token sem expiration (considerado como um token forjado)")
            void shouldThrowWhenTokenHasNoExpiration() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now.minus(1, ChronoUnit.HOURS))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                // mesmo conteúdo e mesma assinatura, apenas a expiração é adicionada no token válido
                String tokenWithoutExp = builder.sign(signAlgorithm);
                String validToken = builder.withExpiresAt(now.plus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(tokenWithoutExp));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token com o payload adulterado após a assinatura")
            void shouldThrowWhenPayloadIsTampered() {
                Instant now = Instant.now();

                String validToken = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString())
                        .sign(Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8)));

                // estrutura do jwt: header.payload.signature
                String[] parts = validToken.split("\\.");
                String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);

                // tenta virar admin trocando a role, mas mantém a assinatura original
                String tamperedPayload = payload.replace("ROLE_USER", "ROLE_PLATFORM_ADMIN");
                String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedPayload.getBytes(StandardCharsets.UTF_8));
                String tamperedToken = parts[0] + "." + encodedPayload + "." + parts[2];

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                // o token adulterado continua legível e com a role trocada, só a assinatura não confere
                assertEquals(List.of("ROLE_PLATFORM_ADMIN"), JWT.decode(tamperedToken).getClaim("roles").asList(String.class));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(tamperedToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            void shouldThrowWhenTokenIsUnsigned() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now.minus(1, ChronoUnit.HOURS))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                String validToken = builder.withExpiresAt(now.plus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);
                String tokenWithoutAlgorithm = builder.sign(Algorithm.none());

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(tokenWithoutAlgorithm));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            void shouldThrowWhenTokenTypeIsMissing() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now.minus(1, ChronoUnit.HOURS))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                String validToken = builder.withExpiresAt(now.plus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);
                String tokenWithoutType = builder.withClaim("token_type", (String) null).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(tokenWithoutType));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token sem o familyId, que identifica a sessão")
            void shouldThrowWhenFamilyIdIsMissing() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                // o builder é mutável: o token sem familyId precisa ser assinado antes do válido
                String tokenWithoutFamilyId = builder.sign(signAlgorithm);
                String validToken = builder.withClaim("familyId", UUID.randomUUID().toString()).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(tokenWithoutFamilyId));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token sem o subject, que identifica o usuário")
            void shouldThrowWhenSubjectIsMissing() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                // o builder é mutável: o token sem subject precisa ser assinado antes do válido
                String tokenWithoutSubject = builder.sign(signAlgorithm);
                String validToken = builder.withSubject(UUID.randomUUID().toString()).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(tokenWithoutSubject));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token com o subject que não é um UUID")
            void shouldThrowWhenSubjectIsNotUuid() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"))
                        .withClaim("customerId", UUID.randomUUID().toString());

                // mesmo conteúdo e mesma assinatura, apenas o subject muda
                String validToken = builder.withSubject(UUID.randomUUID().toString()).sign(signAlgorithm);
                String invalidSubjectToken = builder.withSubject("not-a-uuid").sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                // a assinatura é válida, o erro vem da conversão do subject para UUID
                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(invalidSubjectToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token com o customerId que não é um UUID")
            void shouldThrowWhenCustomerIdIsNotUuid() {
                Instant now = Instant.now();
                Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plusMillis(ACCESS_TOKEN_VALIDITY))
                        .withClaim("token_type", "access")
                        .withClaim("familyId", UUID.randomUUID().toString())
                        .withClaim("roles", List.of("ROLE_USER"));

                // mesmo conteúdo e mesma assinatura, apenas o customerId muda
                String validToken = builder.withClaim("customerId", UUID.randomUUID().toString()).sign(signAlgorithm);
                String invalidCustomerIdToken = builder.withClaim("customerId", "not-a-uuid").sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeAccess(validToken));

                // um customerId inválido não pode ser tratado como ausente (null)
                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeAccess(invalidCustomerIdToken));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }
        }
    }

    @Nested
    class decodeRefresh {

        @Test
        @DisplayName("deve extrair todas as claims de um refresh token válido")
        void shouldDecodeAllClaimsFromValidRefreshToken() {
            Instant now = Instant.now();
            UUID userAccountId = UUID.randomUUID();
            UUID jti = UUID.randomUUID();
            UUID familyId = UUID.randomUUID();

            // token montado à mão, sem depender do issueTokens do provider
            String token = JWT.create()
                    .withSubject(userAccountId.toString())
                    .withJWTId(jti.toString())
                    .withIssuer(ISSUER)
                    .withIssuedAt(now)
                    .withExpiresAt(now.plus(2, ChronoUnit.HOURS))
                    .withClaim("token_type", "refresh")
                    .withClaim("familyId", familyId.toString())
                    .sign(Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8)));

            RefreshTokenClaims result = provider.decodeRefresh(token);

            assertEquals(userAccountId, result.userAccountId());
            assertEquals(jti, result.jti());
            assertEquals(familyId, result.sessionId());
        }
        
        @Nested
        class failureCases {

            private final Instant now = Instant.now();
            private final Algorithm signAlgorithm = Algorithm.HMAC256(SECRET.getBytes(StandardCharsets.UTF_8));

            @ParameterizedTest
            @NullAndEmptySource
            void shouldThrowWhenTokenIsNullOrBlank(String invalidToken) {
                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeRefresh(invalidToken));

                assertEquals("Token inválido", ex.getMessage());
            }

            @Test
            @DisplayName("deve rejeitar um token malformado")
            void shouldThrowWhenTokenIsMalformed() {
                assertRejected("abd.deff");
            }

            @Test
            @DisplayName("deve rejeitar um access token usado como refresh token")
            void shouldRejectAccessTokenUsedAsRefreshToken() {
                JWTCreator.Builder builder = refreshTokenBuilder().withExpiresAt(now.plus(2, ChronoUnit.HOURS));

                // o jti é mantido no access token, para que a rejeição venha apenas do tipo
                String validToken = builder.sign(signAlgorithm);
                String accessToken = builder.withClaim("token_type", "access").sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(accessToken);
            }

            @Test
            @DisplayName("deve rejeitar um token assinado com uma secret diferente da configurada")
            void shouldThrowWhenSignedWithDifferentSecret() {
                String differentSecret = "another_jwt_secret_with_at_least_32_bytes";
                JWTCreator.Builder builder = refreshTokenBuilder().withExpiresAt(now.plus(2, ChronoUnit.HOURS));

                String validToken = builder.sign(signAlgorithm);
                String forgedToken = builder.sign(Algorithm.HMAC256(differentSecret.getBytes(StandardCharsets.UTF_8)));

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(forgedToken);
            }

            @Test
            @DisplayName("deve rejeitar um token emitido por um issuer diferente do configurado")
            void shouldThrowWhenIssuerIsDifferent() {
                JWTCreator.Builder builder = refreshTokenBuilder().withExpiresAt(now.plus(2, ChronoUnit.HOURS));

                String validToken = builder.sign(signAlgorithm);
                String differentIssuerToken = builder.withIssuer("another_issuer").sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(differentIssuerToken);
            }

            @Test
            @DisplayName("deve rejeitar um token expirado")
            void shouldThrowWhenTokenIsExpired() {
                JWTCreator.Builder builder = refreshTokenBuilder();

                String validToken = builder.withExpiresAt(now.plus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);
                String expiredToken = builder.withExpiresAt(now.minus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(expiredToken);
            }

            @Test
            @DisplayName("deve rejeitar um token sem expiration (considerado como um token forjado)")
            void shouldThrowWhenTokenHasNoExpiration() {
                JWTCreator.Builder builder = refreshTokenBuilder();

                // o builder é mutável: o token sem expiração precisa ser assinado antes do válido
                String tokenWithoutExp = builder.sign(signAlgorithm);
                String validToken = builder.withExpiresAt(now.plus(5, ChronoUnit.MINUTES)).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(tokenWithoutExp);
            }

            @Test
            @DisplayName("deve rejeitar um token sem o subject, que identifica o usuário")
            void shouldThrowWhenSubjectIsMissing() {
                // montado sem o refreshTokenBuilder, que já inclui o subject
                JWTCreator.Builder builder = JWT.create()
                        .withJWTId(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plus(2, ChronoUnit.HOURS))
                        .withClaim("token_type", "refresh")
                        .withClaim("familyId", UUID.randomUUID().toString());

                // o builder é mutável: o token sem subject precisa ser assinado antes do válido
                String tokenWithoutSubject = builder.sign(signAlgorithm);
                String validToken = builder.withSubject(UUID.randomUUID().toString()).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(tokenWithoutSubject);
            }

            @Test
            @DisplayName("deve rejeitar um token sem o jti, que identifica o próprio refresh token")
            void shouldThrowWhenJtiIsMissing() {
                // montado sem o refreshTokenBuilder, que já inclui o jti
                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plus(2, ChronoUnit.HOURS))
                        .withClaim("token_type", "refresh")
                        .withClaim("familyId", UUID.randomUUID().toString());

                // o builder é mutável: o token sem jti precisa ser assinado antes do válido
                String tokenWithoutJti = builder.sign(signAlgorithm);
                String validToken = builder.withJWTId(UUID.randomUUID().toString()).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(tokenWithoutJti);
            }

            @Test
            @DisplayName("deve rejeitar um token sem o familyId, que identifica a sessão")
            void shouldThrowWhenFamilyIdIsMissing() {
                // montado sem o refreshTokenBuilder, que já inclui o familyId
                JWTCreator.Builder builder = JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withJWTId(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now)
                        .withExpiresAt(now.plus(2, ChronoUnit.HOURS))
                        .withClaim("token_type", "refresh");

                // o builder é mutável: o token sem familyId precisa ser assinado antes do válido
                String tokenWithoutFamilyId = builder.sign(signAlgorithm);
                String validToken = builder.withClaim("familyId", UUID.randomUUID().toString()).sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));
                assertRejected(tokenWithoutFamilyId);
            }

            @Test
            @DisplayName("deve rejeitar um token com o jti que não é um UUID")
            void shouldThrowWhenJtiIsNotUuid() {
                JWTCreator.Builder builder = refreshTokenBuilder().withExpiresAt(now.plus(2, ChronoUnit.HOURS));

                String validToken = builder.sign(signAlgorithm);
                String invalidJtiToken = builder.withJWTId("not-a-uuid").sign(signAlgorithm);

                assertDoesNotThrow(() -> provider.decodeRefresh(validToken));

                // a assinatura é válida, o erro vem da conversão do jti para UUID
                assertRejected(invalidJtiToken);
            }

            // refresh token com todas as claims válidas, exceto a expiração, definida em cada teste
            private JWTCreator.Builder refreshTokenBuilder() {
                return JWT.create()
                        .withSubject(UUID.randomUUID().toString())
                        .withJWTId(UUID.randomUUID().toString())
                        .withIssuer(ISSUER)
                        .withIssuedAt(now.minus(1, ChronoUnit.HOURS))
                        .withClaim("token_type", "refresh")
                        .withClaim("familyId", UUID.randomUUID().toString());
            }

            private void assertRejected(String token) {
                InvalidJwtAuthenticationToken ex = assertThrows(InvalidJwtAuthenticationToken.class, () -> provider.decodeRefresh(token));

                assertEquals("Token expirado ou inválido", ex.getMessage());
            }
        }
    }
}