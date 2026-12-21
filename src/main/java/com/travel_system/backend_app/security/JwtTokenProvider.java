package com.travel_system.backend_app.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.RegisteredClaims;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.travel_system.backend_app.exceptions.InvalidJwtAuthenticationToken;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.AuthTokens;
import com.travel_system.backend_app.model.dtos.security.LoginResponseDTO;
import com.travel_system.backend_app.model.dtos.security.RefreshTokenResponseDTO;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.security.dto.AccessTokenClaims;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import com.travel_system.backend_app.security.dto.RefreshTokenClaims;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.RefreshTokenService;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class JwtTokenProvider {
    private final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    @Value("${jwt_secret}")
    private String secret;
    @Value("${jwt.access-token-length}")
    private long accessTokenValidity;
    @Value("${jwt.issuer}")
    private String issuer;

    private Algorithm algorithm = null;

    private JWTVerifier accessVerifier;
    private JWTVerifier refreshVerifier;

    private static final int MIN_SECRET_BYTES = 32;

    // nome das claims
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_CUSTOMER_ID = "customerId";
    private static final String CLAIM_SID = "familyId";
    private static final String CLAIM_TOKEN_TYPE = "token_type";

    // tipos de tokens
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    // roles que não possuem customerId nunca
    private static final List<String> NO_CUSTOMER_ROLES = List.of("ROLE_UNASSIGNED", "ROLE_PLATFORM_ADMIN");

    private final CustomerTimeService customerTimeService;

    public JwtTokenProvider(CustomerTimeService customerTimeService) {
        this.customerTimeService = customerTimeService;
    }

    @PostConstruct
    protected void init() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("secret null ou curta demais");
        }

        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("issuer nulo ou vazio");
        }

        if (accessTokenValidity <= 0) {
            throw new IllegalStateException("jwt.access-token-length deve ser maior que zero");
        }

        algorithm = Algorithm.HMAC256(secret.getBytes(StandardCharsets.UTF_8));

        // monta os verificadores
        accessVerifier = JWT.require(algorithm)
                .withIssuer(issuer)
                .withClaim(CLAIM_TOKEN_TYPE, TYPE_ACCESS)
                .withClaimPresence(RegisteredClaims.SUBJECT)
                .withClaimPresence(CLAIM_SID)
                .withClaimPresence(RegisteredClaims.EXPIRES_AT)
                .build();


        refreshVerifier = JWT.require(algorithm)
                .withIssuer(issuer)
                .withClaim(CLAIM_TOKEN_TYPE, TYPE_REFRESH)
                .withClaimPresence(RegisteredClaims.SUBJECT)
                .withClaimPresence(RegisteredClaims.JWT_ID)
                .withClaimPresence(RegisteredClaims.EXPIRES_AT)
                .withClaimPresence(CLAIM_SID)
                .build();
    }

    // único ponto de emissão de tokens no sistema
    public IssuedTokens issueTokens(UUID userAccountId, List<String> roles, UUID customerId, RefreshTokenService.RefreshSession refreshSession) {
        Instant now = now();
        Instant accessExpiresAt = now.plusMillis(accessTokenValidity);

        String accessToken = buildAccessToken(userAccountId, roles, customerId, refreshSession.familyId(), now, accessExpiresAt);
        String refreshToken = buildRefreshToken(userAccountId, refreshSession, now);

        return new IssuedTokens(accessToken, accessExpiresAt, refreshToken, refreshSession.expiresAt(), now);
    }

    // constrói o access token
    private String buildAccessToken(UUID userAccountId, List<String> roles, UUID customerId, UUID familyId, Instant now, Instant expiresAt) {
        JWTCreator.Builder builder = JWT.create()
                .withSubject(userAccountId.toString())
                .withIssuer(issuer)
                .withIssuedAt(now)
                .withExpiresAt(expiresAt)
                .withClaim(CLAIM_TOKEN_TYPE, TYPE_ACCESS)
                .withClaim(CLAIM_SID, familyId.toString())
                .withClaim(CLAIM_ROLES, roles);

        // apenas usuários vinculados a um customer carregam o customerId
        if (requiresCustomer(roles)) {
            if (customerId == null) {
                throw new IllegalStateException("Usuário sem customer vinculado");
            }

            builder.withClaim(CLAIM_CUSTOMER_ID, customerId.toString());
        }

        return builder.sign(algorithm);
    }

    // refresh mínimo: roles e customerId são recarregados do banco no refresh
    private String buildRefreshToken(UUID userAccountId, RefreshTokenService.RefreshSession session, Instant now) {
        return JWT.create()
                .withSubject(userAccountId.toString())
                .withJWTId(session.jti().toString())
                .withIssuer(issuer)
                .withIssuedAt(now)
                .withExpiresAt(session.expiresAt())
                .withClaim(CLAIM_TOKEN_TYPE, TYPE_REFRESH)
                .withClaim(CLAIM_SID, session.familyId().toString())
                .sign(algorithm);
    }

    private boolean requiresCustomer(List<String> roles) {
        return Collections.disjoint(NO_CUSTOMER_ROLES, roles);
    }

    public String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");

        if (bearerToken != null && bearerToken.startsWith("Bearer ")) return bearerToken.substring("Bearer ".length());

        else return null;
    }

    // monta o dto com as informações das claims extraídas do accesstoken
    public AccessTokenClaims decodeAccess(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidJwtAuthenticationToken("Token inválido");
        }

        try {
            DecodedJWT verify = accessVerifier.verify(token);

            // recupera as claims e monta o dto
            Claim userAccountIdClaim = verify.getClaim("sub");
            Claim rolesClaim = verify.getClaim(CLAIM_ROLES);
            Claim customerIdClaim = verify.getClaim(CLAIM_CUSTOMER_ID);
            Claim sessionIdClaim = verify.getClaim(CLAIM_SID);
            Claim issuedAtClaim = verify.getClaim("iat");

            return new AccessTokenClaims(
                    UUID.fromString(userAccountIdClaim.asString()),
                    rolesClaim.asList(String.class),

                    customerIdClaim.isMissing() || customerIdClaim.isNull() ? null : UUID.fromString(customerIdClaim.asString()),

                    UUID.fromString(sessionIdClaim.asString()),
                    issuedAtClaim.asInstant()
            );

        } catch (JWTVerificationException | IllegalArgumentException e) {
            log.debug("[decodeAccess] - token expirado ou inválido. Detalhes: {} ", e.getMessage(), e);

            throw new InvalidJwtAuthenticationToken("Token expirado ou inválido");
        }
    }

    // monta o dto com as informações das claims extraídas do refreshtoken
    public RefreshTokenClaims decodeRefresh(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidJwtAuthenticationToken("Token inválido");
        }

        try {
            DecodedJWT verify = refreshVerifier.verify(token);

            // recupera as claims e monta o dto
            Claim userAccountIdClaim = verify.getClaim("sub");
            Claim jtiClaim = verify.getClaim("jti");
            Claim sessionIdClaim = verify.getClaim(CLAIM_SID);

            return new RefreshTokenClaims(
                    UUID.fromString(userAccountIdClaim.asString()),
                    UUID.fromString(jtiClaim.asString()),
                    UUID.fromString(sessionIdClaim.asString())
            );

        } catch (JWTVerificationException | IllegalArgumentException e) {
            log.debug("[decodeRefresh] - token expirado ou inválido. Detalhes: {} ", e.getMessage(), e);

            throw new InvalidJwtAuthenticationToken("Token expirado ou inválido");
        }
    }

    private Instant now() {
        return customerTimeService.instant();
    }
}
