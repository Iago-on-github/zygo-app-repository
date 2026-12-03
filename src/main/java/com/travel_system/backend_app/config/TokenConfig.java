package com.travel_system.backend_app.config;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.travel_system.backend_app.exceptions.InvalidJwtAuthenticationToken;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.AuthTokens;
import com.travel_system.backend_app.model.dtos.security.LoginResponseDTO;
import com.travel_system.backend_app.model.dtos.security.RefreshTokenResponseDTO;
import com.travel_system.backend_app.model.enums.UserAccountType;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.checkerframework.checker.units.qual.A;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
public class TokenConfig {

    @Value("${jwt_secret}")
    private String secret;

    @Value("${jwt.token.expires-length}")
    private Integer validityInMilliseconds;

    Algorithm algorithm = null;

    private final UserDetailsService userDetailsService;

    public TokenConfig(UserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @PostConstruct
    protected void init() {
        secret = Base64.getEncoder().encodeToString(secret.getBytes());
        algorithm = Algorithm.HMAC256(secret.getBytes());
    }

    public LoginResponseDTO createAccessToken(UUID userAccountId, String email, List<String> roles, UUID customerId, UserAccountType userAccountType)  {
        Instant now = Instant.now();
        Instant validity = now.plus(validityInMilliseconds, ChronoUnit.MILLIS);

        var accessToken = getAccessToken(userAccountId, email, roles, now, validity, customerId, userAccountType);
        var refreshToken = getRefreshToken(userAccountId, email, roles, now, customerId, userAccountType);

        return new LoginResponseDTO(email, true, now, validity, accessToken, refreshToken);
    }

    private String getAccessToken(UUID userAccountId, String email, List<String> roles, Instant now, Instant validity, UUID customerId, UserAccountType userAccountType) {
        String issuerUri = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();

        JWTCreator.Builder builder = JWT.create()
                .withClaim("roles", roles)
                .withClaim("userAccountId", userAccountId.toString())
                .withIssuedAt(now)
                .withExpiresAt(validity)
                .withSubject(email)
                .withIssuer(issuerUri);

        if (!isPlatformAdmin(roles) && userAccountType != UserAccountType.UNASSIGNED) {
            builder.withClaim("customerId", customerId.toString());
        }

        return builder.sign(algorithm).strip();
    }

    private String getRefreshToken(UUID userAccountId, String email, List<String> roles, Instant now, UUID customerId, UserAccountType userAccountType) {
        Instant validityRefreshToken = now.plus(validityInMilliseconds * 3, ChronoUnit.MILLIS);

        JWTCreator.Builder builder = JWT.create()
                .withClaim("roles", roles)
                .withClaim("userAccountId", userAccountId.toString())
                .withIssuedAt(now)
                .withExpiresAt(validityRefreshToken)
                .withSubject(email);

        if (!isPlatformAdmin(roles) && userAccountType != UserAccountType.UNASSIGNED) {
            builder.withClaim("customerId", customerId.toString());
        }

        return builder.sign(algorithm).strip();
    }

    public RefreshTokenResponseDTO refreshToken(String refreshToken, UserAccountType userAccountType) {
        if (refreshToken.contains("Bearer ")) refreshToken = refreshToken.substring("Bearer ".length());

        JWTVerifier jwtVerifier = JWT.require(algorithm).build();
        DecodedJWT decodedJWT = jwtVerifier.verify(refreshToken);

        String email = decodedJWT.getSubject();
        List<String> roles = decodedJWT.getClaim("roles").asList(String.class);
        String userAccountId = decodedJWT.getClaim("userAccountId").asString();

        UUID customerId = null;

        if (!isPlatformAdmin(roles) && userAccountType != UserAccountType.UNASSIGNED) {
            String strCustomerId = decodedJWT.getClaim("customerId").asString();
            customerId = UUID.fromString(strCustomerId);
        }

        // chama o metodo e retorna somente os campos necessários
        LoginResponseDTO token = createAccessToken(UUID.fromString(userAccountId), email, roles, customerId, userAccountType);

        return new RefreshTokenResponseDTO(token.accessToken(), token.refreshToken(), token.expiration());
    }

    // extrai infos de autenticacao do token
    public Authentication getAuthentication(String token) {
        DecodedJWT decodedJWT = decodedToken(token);
        UserDetails userDetails = userDetailsService.loadUserByUsername(decodedJWT.getSubject());
        return new UsernamePasswordAuthenticationToken(userDetails, "", userDetails.getAuthorities());
    }

    // valida e decodifica o token jwt
    private DecodedJWT decodedToken(String token) {
        JWTVerifier verifier = JWT.require(algorithm).build();
        return verifier.verify(token);
    }

    public String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");

        if (bearerToken != null && bearerToken.startsWith("Bearer ")) return bearerToken.substring("Bearer ".length());

        else return null;
    }

    public String getSubjectFromToken(String token) {
        DecodedJWT decodedJWT = decodedToken(token);

        return decodedJWT.getSubject();
    }

    public Instant getIssuedAtAsInstant(String token) {
        DecodedJWT decodedJWT = decodedToken(token);

        return decodedJWT.getClaim("iat").asInstant();
    }

    public UUID getCustomerIdFromToken(String token) {
        DecodedJWT decodedJWT = decodedToken(token);

        return UUID.fromString(decodedJWT.getClaim("customerId").asString());
    }

    public Boolean validateToken(String token) {
        DecodedJWT decodedJWT = decodedToken(token);
        try {
            return !decodedJWT.getExpiresAt().before(new Date());
        } catch(Exception e) {
            throw new InvalidJwtAuthenticationToken("Token expirado ou inválido");
        }
    }

    public boolean isPlatformAdmin(List<String> roles) {
        return roles.stream().anyMatch(r -> r.equals("ROLE_PLATFORM_ADMIN"));
    }

    public List<String> getRolesFromToken(String token) {
        DecodedJWT decodedJWT = decodedToken(token);

        return decodedJWT.getClaim("roles").asList(String.class);
    }

    public UUID getIdFromToken(String token) {
        DecodedJWT decodedJWT = decodedToken(token);

        String userAccountIdStr = decodedJWT.getClaim("userAccountId").asString();

        return UUID.fromString(userAccountIdStr);
    }

    public AuthTokens generateBothTokens(UserAccount userAccount, UUID customerId) {
        List<String> permissions = userAccount.getPermissions().stream().map(Permissions::getDescription).toList();

        LoginResponseDTO tokens = createAccessToken(userAccount.getId(), userAccount.getEmail(), permissions, customerId, userAccount.getUserAccountType());

        return new AuthTokens(tokens.accessToken(), tokens.refreshToken());
    }

}
