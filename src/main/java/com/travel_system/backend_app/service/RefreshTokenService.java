package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.InvalidRefreshTokenException;
import com.travel_system.backend_app.exceptions.RefreshTokenReuseDetectedException;
import com.travel_system.backend_app.model.RefreshToken;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/*
 * responsável por controlar o ciclo de vida das sessões com conceito de famílias e rotação de refresh tokens, onde:
 *
 * cada login cria uma família nova e derruba as anteriores (apenas uma session por usuário)
 * cada refresh consome o token atual e cria o sucessor na mesma família, garante a rotação do token
 * reuso de um token já consumido fora da janela de tolerância derruba a família inteira
 * a família tem um teto absoluto (sessionExpiresAt), copiado de token em token
 * */

@Service
public class RefreshTokenService {
    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private static final String SESSION_ENDED_MESSAGE = "A sessão expirou ou foi encerrada. Realize login novamente para continuar";

    private final RefreshTokenRepository refreshTokenRepository;
    private final CustomerTimeService customerTimeService;

    private final Duration refreshTokenValidity;
    private final Duration sessionMaxDuration;
    private final Duration reuseGracePeriod;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
                               CustomerTimeService customerTimeService,
                               @Value("${jwt.refresh-token-length}") long refreshTokenValidityMillis,
                               @Value("${jwt.session-max-duration}") Duration sessionMaxDuration,
                               @Value("${jwt.refresh-reuse-grace}") Duration reuseGracePeriod) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.customerTimeService = customerTimeService;
        this.refreshTokenValidity = Duration.ofMillis(refreshTokenValidityMillis);
        this.sessionMaxDuration = sessionMaxDuration;
        this.reuseGracePeriod = reuseGracePeriod;
    }

    public record RefreshSession(UUID jti, UUID familyId, Instant expiresAt) {
    }

    /*
     * login: derruba qualquer sessão anterior do usuário e abre uma família nova
     * */
    @Transactional
    public RefreshSession startSession(UUID userAccountId) {
        Instant now = now();

        // uma sessão por usuário, um novo login encerra as anteriores
        refreshTokenRepository.revokeAllActiveByUser(userAccountId, TokenRevokedReason.NEW_LOGIN, now);

        Instant sessionExpiresAt = now.plus(sessionMaxDuration);

        RefreshToken token = buildToken(userAccountId, UUID.randomUUID(), now, sessionExpiresAt);
        refreshTokenRepository.save(token);

        return toSession(token);
    }

    /*
     * rotate do refresh token,  consome o token atual e devolve o sucessor
     *
     * noRollbackFor usado para garantir que, no reuso, a revogação da família seja  persistida mesmo com a exceção declarada no parâmetro
     * o metodo que chama rotate também implementa o mesmo noRollbackFor
     * */
    @Transactional(noRollbackFor = RefreshTokenReuseDetectedException.class)
    public RefreshSession rotate(UUID jti, UUID familyId, UUID userAccountId) {
        Instant now = now();

        // requisições simultâneas com o mesmo token são processadas uma por vez através de um lock perssimista
        RefreshToken current = refreshTokenRepository.findByIdForUpdate(jti)
                .orElseThrow(this::sessionEnded);

        // o registro precisa pertencer à mesma sessão e ao mesmo usuário do token apresentado
        if (!current.getFamilyId().equals(familyId) || !current.getUserAccountId().equals(userAccountId)) {
            throw sessionEnded();
        }

        // revogado por logout, novo login, troca de senha, anonimização ou reuso anterior
        if (current.getRevokedAt() != null) {
            throw sessionEnded();
        }

        // expirado ou teto da sessão (valores globais app.properties) atingido, pois expiresAt nunca passa de sessionExpiresAt
        if (!current.getExpiresAt().isAfter(now)) {
            throw sessionEnded();
        }

        // lida com token já consumido devido a corrida entre abas (usa tolerância) ou reuso
        if (current.getUsedAt() != null) {
            return handleAlreadyUsed(current, now);
        }

        RefreshToken successor = buildToken(current.getUserAccountId(), current.getFamilyId(), now, current.getSessionExpiresAt());

        current.setUsedAt(now);
        current.setReplacedById(successor.getId());

        refreshTokenRepository.save(successor);

        return toSession(successor);
    }

    // logout da sessão atual
    @Transactional
    public void revokeFamily(UUID familyId, TokenRevokedReason reason) {
        refreshTokenRepository.revokeFamily(familyId, reason, now());
    }

    // troca de senha, anonimização ou "sair de todos os dispositivos"
    @Transactional
    public void revokeAllForUser(UUID userAccountId, TokenRevokedReason reason) {
        refreshTokenRepository.revokeAllActiveByUser(userAccountId, reason, now());
    }

    /*
     * se dentro da janela de tolerância e com o sucessor ainda ativo, corrida entre abas,
     * devolve o sucessor para que o chamador assine novamente um refresh JWT apontando para ele
     *
     * fora disso, considera reuso e derruba a família inteira
     * */
    private RefreshSession handleAlreadyUsed(RefreshToken used, Instant now) {
        boolean withinGracePeriod = !now.isAfter(used.getUsedAt().plus(reuseGracePeriod));

        if (withinGracePeriod && used.getReplacedById() != null) {
            Optional<RefreshToken> successor = refreshTokenRepository.findById(used.getReplacedById());

            if (successor.isPresent() && isActive(successor.get(), now)) {
                return toSession(successor.get());
            }
        }

        refreshTokenRepository.revokeFamily(used.getFamilyId(), TokenRevokedReason.REUSE_DETECTED, now);

        log.warn("Reuso de refresh token detectado. userAccountId={}, familyId={}", used.getUserAccountId(), used.getFamilyId());

        // mesma mensagem dos demais casos, o cliente não deve saber que o reuso foi detectado
        throw new RefreshTokenReuseDetectedException(SESSION_ENDED_MESSAGE);
    }

    private RefreshToken buildToken(UUID userAccountId, UUID familyId, Instant now, Instant sessionExpiresAt) {
        // a validade do refresh nunca ultrapassa o teto da sessão
        Instant expiresAt = earliest(now.plus(refreshTokenValidity), sessionExpiresAt);

        RefreshToken token = new RefreshToken();

        // id gerado na aplicação: é o jti do JWT e precisa ser conhecido antes de assinar
        token.setId(UUID.randomUUID());
        token.setUserAccountId(userAccountId);
        token.setFamilyId(familyId);
        token.setCreatedAt(now);
        token.setExpiresAt(expiresAt);
        token.setSessionExpiresAt(sessionExpiresAt);

        return token;
    }

    private boolean isActive(RefreshToken token, Instant now) {
        return token.getUsedAt() == null
                && token.getRevokedAt() == null
                && token.getExpiresAt().isAfter(now);
    }

    private RefreshSession toSession(RefreshToken token) {
        return new RefreshSession(token.getId(), token.getFamilyId(), token.getExpiresAt());
    }

    private InvalidRefreshTokenException sessionEnded() {
        return new InvalidRefreshTokenException(SESSION_ENDED_MESSAGE);
    }

    private static Instant earliest(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    private Instant now() {
        return customerTimeService.instant();
    }
}

/*
* jti = identificador único do próprio token, usado para impedir reuso ou revogação individual.
* sid (session id) = identifica a sessão de autenticação associada ao portador do token.
* exp = expiresAt
* */
