package com.travel_system.backend_app.service;

import com.travel_system.backend_app.guards.CustomerAccessGuard;
import com.travel_system.backend_app.repository.RefreshTokenRepository;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.DriverRepository;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.security.dto.AccessTokenClaims;
import com.travel_system.backend_app.security.dto.RefreshTokenClaims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class RabbitMQAuthService {
    private final JwtTokenProvider jwtTokenProvider;
    private final TravelService travelService;

    private final CustomerAccessGuard customerAccessGuard;

    private final RefreshTokenRepository refreshTokenRepository;
    private final StudentRepository studentRepository;
    private final DriverRepository driverRepository;
    private final UserAccountRepository userAccountRepository;

    @Value("${spring.rabbitmq.username}")
    private String rabbitmq_user;
    @Value("${spring.rabbitmq.password}")
    private String rabbitmq_password;

    private final Logger log = LoggerFactory.getLogger(RabbitMQAuthService.class);

    public RabbitMQAuthService(JwtTokenProvider jwtTokenProvider, TravelService travelService, CustomerAccessGuard customerAccessGuard, RefreshTokenRepository refreshTokenRepository, StudentRepository studentRepository, DriverRepository driverRepository, UserAccountRepository userAccountRepository) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.travelService = travelService;
        this.customerAccessGuard = customerAccessGuard;
        this.refreshTokenRepository = refreshTokenRepository;
        this.studentRepository = studentRepository;
        this.driverRepository = driverRepository;
        this.userAccountRepository = userAccountRepository;
    }

    // rabbitMq authorization - valida token e libera acesso
    public boolean authenticateMessaging(String username, String password) {
        // verifica se é o próprio sistema tentando autenticar
        if (rabbitmq_user.equals(username) && rabbitmq_password.equals(password)) {
            log.info("[authenticateMessaging] Backend do sistema autorizado com sucesso.");
            return true;
        }

        // validação de users (student/driver)
        try {
            AccessTokenClaims accessTokenClaims = jwtTokenProvider.decodeAccess(password);

            // verifica a integridade do customer
            customerAccessGuard.assertActive(accessTokenClaims.customerId());

            // valida session ativa
            boolean isSessionActive = refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId());

            if (!isSessionActive) {
                log.warn("[authenticateMessaging] Token inválido para o usuário.");
                return false;
            }

            UUID idFromToken;
            try {
                idFromToken = UUID.fromString(username);
            } catch (IllegalArgumentException e) {
                log.warn("[authenticateMessaging] formato de UUID inválido");
                return false;
            }

            UserAccount user = userAccountRepository.findById(accessTokenClaims.userAccountId())
                    .orElse(null);

            if (user == null) {
                log.warn("[authenticateMessaging] ID divergente do Token ou usuário inativo.");
                return false;
            }

            if (user.getAnonymizedAt() != null) {
                log.warn("[authenticateMessaging] usuário anonimizado no sistema.");
                return false;
            }

            UserAccountType userAccountType = user.getUserAccountType();

            // verifica se é um STUDENT ou DRIVER
            if (userAccountType != UserAccountType.STUDENT && userAccountType != UserAccountType.DRIVER) {
                log.warn("[authenticateMessaging] Tipo de usuário não permitido para esta conexão: {}", userAccountType);
                return false;
            }

            // verifica se o estudante ou motorista existe e está ativo no sistema
            boolean isValidUser = isValidAndActiveUser(idFromToken, accessTokenClaims, userAccountType);

            if (!isValidUser) {
                log.warn("[authenticateMessaging] Usuário não encontrado, ID divergente ou status inativo.");
                return false;
            }

            log.info("[authenticateMessaging] Login de usuário autorizado.");
            return true;

        } catch (Exception e) {
            log.error("[authenticateMessaging] Erro ao processar autenticação de mensageria: {}", e.getMessage());
            return false;
        }
    }

    public boolean authenticateVHost(String usernameId, String vhost, String ip) {
        if ("/".equals(vhost)) {
            log.debug("acesso ao vHost permitido ao ip: {}", ip);
            return true;
        }

        log.warn("vHost negado. vhost={} ip={}", vhost, ip);
        return false;
    }

    public boolean authenticateResource(String username, String vhost, String resource, String name, String permission) {
        // nunca permite criar ou deletar estruturas no servidor
        if (permission.equals("configure")) {
            log.warn("tentativa de configuração do servidor negada.");
            return false;
        }

        // permite leitura de exchanges públicas
        if (permission.equals("read") || permission.equals("write")) {
            log.info("resource={}, permission={}, name={}", resource, permission, name);
            return resource.equals("topic");
        }

        return false;
    }

    public boolean authenticateTopic(String usernameId, String routingKey, String permission) {
        Matcher matcher = TOPIC_PATTERN.matcher(routingKey);

        // valida a estrutura da routingKey recebida
        if (!matcher.matches()) {
            log.warn("[authenticateTopic] Estrutura de tópico inválida: {}", routingKey);
            return false;
        }

        String costumerIdStr = matcher.group(1);
        String travelIdStr = matcher.group(2);

        try {
            UUID customerId = UUID.fromString(costumerIdStr);
            UUID travelId = UUID.fromString(travelIdStr);
            UUID userId = UUID.fromString(usernameId);

            // injeta o customerId do tópico na thread atual
            TenantContext.setCurrentTenant(customerId);

            // valida as permissões já com o hibernate aplicando o tenant nas consultas
            if ("publish".equalsIgnoreCase(permission)) {
                log.info("[authenticateTopic] Validando publicação do Motorista {} na Viagem {}", userId, travelId);
                return travelService.isDriverLogged(usernameId, travelId);
            }

            if ("subscribe".equalsIgnoreCase(permission)) {
                log.info("[authenticateTopic] Validando inscrição do Estudante {} na Viagem {}", userId, travelId);
                return travelService.isStudentLogged(userId, travelId);
            }
        } catch (IllegalArgumentException e) {
            log.error("[authenticateTopic] Erro ao converter UUIDs do tópico ou usuário: {}", e.getMessage());
            return false;
        } finally {
            TenantContext.removeCurrentTenant();
        }

        return false;
    }

    // aceita tanto separadores de barra '/' quanto de ponto '.'
    private static final Pattern TOPIC_PATTERN = Pattern.compile(
            "^tenants[/.]" +
                    "([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})" +
                    "[/.]travels[/.]" +
                    "([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})" +
                    "[/.]location$"
    );

    private boolean isValidAndActiveUser(UUID profileId, AccessTokenClaims claims, UserAccountType userAccountType) {
        if (userAccountType == UserAccountType.STUDENT) {
            return studentRepository.existsByIdAndUserAccountIdAndStatus(profileId, claims.userAccountId(), GeneralStatus.ACTIVE);

        } else if (userAccountType == UserAccountType.DRIVER) {
            return driverRepository.existsByIdAndUserAccountIdAndStatus(profileId, claims.userAccountId(), GeneralStatus.ACTIVE);
        }

        return false;
    }
}

/*
* GUIDE
* Fluxo de auth com o rabbitmq: válida o próprio sistema (back) tentando autenticação ou user externo via JWT
*
*
* */