package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.PasswordChangedEvent;
import com.travel_system.backend_app.events.PasswordRecoveryEvent;
import com.travel_system.backend_app.exceptions.BusinessRuleException;
import com.travel_system.backend_app.exceptions.InvalidRecoveryCodeException;
import com.travel_system.backend_app.exceptions.InvalidResetTokenException;
import com.travel_system.backend_app.exceptions.RecoveryRateLimitedException;
import com.travel_system.backend_app.exceptions.standardError.BusinessRuleError;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.LoginResponseDTO;
import com.travel_system.backend_app.model.dtos.security.PasswordRecoveryResetDTO;
import com.travel_system.backend_app.model.dtos.security.PasswordRecoveryResponseDTO;
import com.travel_system.backend_app.model.enums.BusinessErrorCode;
import com.travel_system.backend_app.model.enums.Channel;
import com.travel_system.backend_app.repository.UserAccountRepository;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.validation.constraints.NotBlank;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.travel_system.backend_app.service.HmacTokenService.*;

/*
* responsável por gerar o código de verificação usado na recuperação de senha
* */

@Service
public class PasswordRecoveryService {

    private final UserAccountRepository userAccountRepository;
    private final StringRedisTemplate redisTemplate;

    private final Clock clock;

    private final UserAccountService userAccountService;
    private final PasswordEncoder passwordEncoder;

    // estrututra "pwd-recovery:limit:{hash-identificador}:{data}
    private static final String RECOVERY_LIMIT_KEY = "pwd-recovery:limit:";

    // estrututra "pwd-recovery:code:{hash-identificador}
    private static final String RECOVERY_CODE_KEY = "pwd-recovery:code:";
    // estrututra "pwd-recovery:reset:{hmac-token}
    private static final String RESET_TOKEN_KEY = "pwd-recovery:reset:";

    private static final ZoneId RECOVERY_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final long LIMIT_KEY_TTL_MARGIN_SECONDS = 3600;

    private static final int CODE_LENGTH = 6;
    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    private static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(5);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${sms-secret-key-approve}")
    private String secretKey;
    private final RedisScript<Long> checkAndIncrementPasswordRecoveryScript;

    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    public PasswordRecoveryService(UserAccountRepository userAccountRepository, StringRedisTemplate redisTemplate, Clock clock, UserAccountService userAccountService, PasswordEncoder passwordEncoder,
                                   @Qualifier("checkAndIncrementPasswordRecoveryScript") RedisScript<Long> checkAndIncrementPasswordRecoveryScript, ApplicationEventPublisher eventPublisher, TransactionTemplate transactionTemplate) {
        this.userAccountRepository = userAccountRepository;
        this.redisTemplate = redisTemplate;
        this.clock = clock;
        this.userAccountService = userAccountService;
        this.passwordEncoder = passwordEncoder;
        this.checkAndIncrementPasswordRecoveryScript = checkAndIncrementPasswordRecoveryScript;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
    }

    public String issueCode(String normalizedIdentifier, Channel channel) {
        String hashIdentifier = calculateTokenHMAC(secretKey, normalizedIdentifier);

        // aplica o limte, podendo lançar too many requests
        applyRequestLimit(hashIdentifier);

        // procura a conta correspondente
        Optional<UserAccount> userAccount = resolveEligibleAccount(channel, normalizedIdentifier);

        String resolveChannel = channel == Channel.EMAIL ? "email" : "telefone";

        if (userAccount.isPresent()) {
            UserAccount account = userAccount.get();

            String code = generateRandomSecurityCode();

            String codeHmac = calculateTokenHMAC(secretKey, code);

            // monta os valores em uma string comum e armazena no redis
            String valuesStr = account.getId().toString() + "|" + channel.name() + "|" + codeHmac;

            putCacheCode(buildCodeKey(hashIdentifier), valuesStr, CODE_TTL);

            // publica evento
            // obs.: o código é apenas carregado em memória, não é salvo no redis
            eventPublisher.publishEvent(new PasswordRecoveryEvent(account.getId(), channel, normalizedIdentifier, code, CODE_TTL));

            return "Se o " + resolveChannel + " inserido estiver correto enviaremos a você um código." ;
        }

        return "Se o " + resolveChannel + " inserido estiver correto enviaremos a você um código." ;
    }

    public PasswordRecoveryResponseDTO verify(String normalizedIdentifier, Channel channel, String code) {
        String hashIdentifier = calculateTokenHMAC(secretKey, normalizedIdentifier);

        // lê o código e apaga em seguida, caso não exista já expirou ou não foi pedido
        String redisStoredCode = redisTemplate.opsForValue().getAndDelete(buildCodeKey(hashIdentifier));

        if (redisStoredCode == null) {
            throw new InvalidRecoveryCodeException("Código inválido ou expirado. Solicite um novo código.");
        }

        String codeHmac = calculateTokenHMAC(secretKey, code);

        String[] cachingCode = redisStoredCode.split("\\|");
        if (!(cachingCode.length == 3)) {
            throw new InvalidRecoveryCodeException("Código inválido ou expirado. Solicite um novo código.");
        }
        String cacheUserAccountIdStr = cachingCode[0];
        String cacheChannelStr = cachingCode[1];
        String cacheHmacCodeStr = cachingCode[2];

        // compara os canais
        if (!cacheChannelStr.equals(channel.name())) {
            throw new InvalidRecoveryCodeException("Código inválido ou expirado. Solicite um novo código.");
        }

        // comapra o hmac guardado com o do código digitado em tempo constante (para comparação dos bytes)
        if (!MessageDigest.isEqual(codeHmac.getBytes(), cacheHmacCodeStr.getBytes())) {
            throw new InvalidRecoveryCodeException("Código inválido ou expirado. Solicite um novo código.");
        }

        UUID userAccountId = UUID.fromString(cacheUserAccountIdStr);
        // confere a conta novamente
        UserAccount userAccount = userAccountRepository.findById(userAccountId)
                .orElseThrow(() -> new InvalidRecoveryCodeException("Código inválido ou expirado. Solicite um novo código."));

        if (userAccount.getAnonymizedAt() != null) {
            throw new InvalidRecoveryCodeException("A sua conta está anonimizada desde: " + userAccount.getAnonymizedAt() + ". Não é possível prosseguir");
        }

        // confere se ainda está elegível
        if (channel == Channel.EMAIL) {
            if (!userAccount.isEmailVerified()) {
                throw new InvalidRecoveryCodeException("Código inválido ou expirado. Solicite um novo código.");
            }
        }

        // gera token de redefinição e armazena no redis com key própria
        String resetToken = generateRandomSecurityToken();

        // calcula o hmac do resettoken antes de salvar
        String calculateResetTokenHMAC = calculateTokenHMAC(secretKey, resetToken);

        String values = userAccount.getId().toString() + "|" + hashIdentifier;

        putCacheCode(buildResetKey(calculateResetTokenHMAC), values, RESET_TOKEN_TTL);

        return new PasswordRecoveryResponseDTO(resetToken, RESET_TOKEN_TTL.toMinutes());
    }

    public void reset(PasswordRecoveryResetDTO dto) {
        String resetKey = buildResetKey(calculateTokenHMAC(secretKey, dto.resetToken()));

        // lê o token
        String redisCaching = redisTemplate.opsForValue().get(resetKey);

        if (redisCaching == null) {
            throw new InvalidResetTokenException("Sessão de redefinição inválida ou expirada. Inicie a recuperação novamente.");
        }

        String[] splitCache = redisCaching.split("\\|");

        if (splitCache.length != 2) {
            throw new InvalidResetTokenException("Sessão de redefinição inválida ou expirada. Inicie a recuperação novamente.");
        }

        String userAccountIdStr = splitCache[0];
        String hashIdentifier = splitCache[1];

        UUID userAccountId = UUID.fromString(userAccountIdStr);

        // carrega a conta pelo id
        UserAccount userAccount = userAccountRepository.findById(userAccountId)
                .orElseThrow(() -> new InvalidResetTokenException("Sessão de redefinição inválida ou expirada. Inicie a recuperação novamente."));

        // faz as verificações
        if (userAccount.getAnonymizedAt() != null) {
            throw new InvalidResetTokenException("Sessão de redefinição inválida ou expirada. Inicie a recuperação novamente.");
        }

        // exception caso a senha seja igual
        if (passwordEncoder.matches(dto.newPassword(), userAccount.getPassword())) {
            throw new BusinessRuleException(BusinessErrorCode.OLD_PASSWORD_ACCOUNT_HAS_NEW_PASSWORD, Map.of());
        }

        // apaga o token conferindo o resultado retornado pelo redis
        // caso retorne false, outra requisição usou o token antes dessa
        Boolean isSuccessDelete = redisTemplate.delete(resetKey);

        if (!Boolean.TRUE.equals(isSuccessDelete)) {
            throw new InvalidResetTokenException("Sessão de redefinição inválida ou expirada. Inicie a recuperação novamente.");
        }

        // troca a senha dentro de uma transação
        transactionTemplate.executeWithoutResult(status -> {
            userAccountService.changePassword(userAccount, passwordEncoder.encode(dto.newPassword()));

            userAccountRepository.save(userAccount);

            // apaga a chave com base no hashIdentifier
            redisTemplate.delete(buildCodeKey(hashIdentifier));

            eventPublisher.publishEvent(new PasswordChangedEvent(userAccount.getId(), userAccount.getEmail(), userAccount.getPasswordChanged()));
        });
    }

    private void putCacheCode(String key, String values, Duration expiresAt) {
        redisTemplate.opsForValue().set(key, values, expiresAt);
    }

    /*
     * aplica o limite diário de pedidos do identificador (o hash do valor normalizado)
     * lança a exceção do 429 quando o pedido não é permitido
     * */
    private void applyRequestLimit(String identifierHash) {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(RECOVERY_ZONE));
        LocalDate today = now.toLocalDate();

        // uma chave por identificador e por dia: à meia-noite, a data muda e o contador recomeça
        String limitKey = RECOVERY_LIMIT_KEY + identifierHash + ":" + today;

        // segundos até a próxima meia-noite de São Paulo (fuso padrão)
        long secondsUntilMidnight = Duration.between(now, today.plusDays(1).atStartOfDay(RECOVERY_ZONE)).getSeconds();

        Long result = redisTemplate.execute(
                checkAndIncrementPasswordRecoveryScript,
                List.of(limitKey),                                                    // KEYS[1]
                String.valueOf(now.toEpochSecond()),                                  // ARGV[1] agora
                String.valueOf(secondsUntilMidnight + LIMIT_KEY_TTL_MARGIN_SECONDS)   // ARGV[2] TTL da chave
        );

        if (result == null) {
            throw new IllegalStateException("Resposta nula do script de limite de recuperação de senha");
        }

        // -1 - o limite do dia acabou, espera até a meia-noite
        if (result == -1) {
            throw new RecoveryRateLimitedException("Tente novamente amanhã.", secondsUntilMidnight);
        }

        // > 0 - ainda dentro da espera entre pedidos
        if (result > 0) {
            throw new RecoveryRateLimitedException("Aguarde alguns minutos para tentar novamente.", result);
        }

        // 0 é permitido, o pedido já foi contado pelo script
    }

    private @NonNull String generateRandomSecurityCode() {
        int code = SECURE_RANDOM.nextInt(1_000_000);

        return String.format("%0" + CODE_LENGTH + "d", code);
    }

    private String buildCodeKey(String hashIdentifier) {
        return RECOVERY_CODE_KEY + hashIdentifier;
    }

    private String buildResetKey(String hmacResetToken) {
        return RESET_TOKEN_KEY + hmacResetToken;
    }

    private Optional<UserAccount> resolveEligibleAccount(Channel channel, String normalizedIdentifier) {
        Optional<UserAccount> account = switch (channel) {
            // pelo email só contas com o e-mail verificado
            case EMAIL -> Optional.ofNullable(userAccountRepository.findUserByEmail(normalizedIdentifier))
                    .filter(UserAccount::isEmailVerified);

            // pelo telefone só quando exatamente um perfil tem esse número
            case SMS -> {
                List<UUID> ids = userAccountRepository.findUserProfileByTelephone(normalizedIdentifier);
                yield ids.size() == 1 ? userAccountRepository.findById(ids.getFirst()) : Optional.empty();
            }
        };

        // contas anonimizadas nunca recuperam
        return account.filter(a -> a.getAnonymizedAt() == null);
    }
}
