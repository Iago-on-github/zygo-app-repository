package com.travel_system.backend_app.listeners;

import com.travel_system.backend_app.events.CloseOpenRabbitMQConnectionsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.UUID;

@Component
public class CloseOpenRabbitMQConnectionsListener {
    private final Logger log = LoggerFactory.getLogger(CloseOpenRabbitMQConnectionsListener.class);

    private final RestClient restClient;

    public CloseOpenRabbitMQConnectionsListener(@Qualifier("rabbitMqManagementRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("closeRabbitMQConnectionsTaskExecutor")
    public void clearOpenRemainderConnections(CloseOpenRabbitMQConnectionsEvent event) {
        List<UUID> studentIds = event.studentIds();
        List<UUID> driverIds = event.driverIds();

        studentIds.forEach(studentId -> {
            String strStudentId = studentId.toString();

            closeConnectionsOf(strStudentId, "A conexao do estudante foi fechada por conta de inativacao do Customer.");
        });

        driverIds.forEach(driverId -> {
            String strDriverId = driverId.toString();

            closeConnectionsOf(strDriverId, "A conexao do motorista foi fechada por conta de inativacao do Customer.");
        });
    }

    // monta o delete
    public void closeConnectionsOf(String username, String reason) {
        try {
            restClient.delete()
                    .uri("/connections/username/{username}", username)
                    .header("X-Reason", reason)
                    .retrieve()
                    .onStatus(status -> status.value() == 404, (req, res) ->
                            log.debug("Usuário {} sem conexão aberta", username))
                    .toBodilessEntity();

            log.debug("Conexões fechadas para o usuário {}", username);
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            log.error("Credenciais ou tags inválidas na API de management do RabbitMQ", e);
        } catch (RestClientException e) {
            log.error("Falha ao fechar as conexões do usuário {}", username, e);
        }
    }

}
