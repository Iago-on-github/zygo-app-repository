package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.SmsProperties;
import com.travel_system.backend_app.interfaces.SmsSenderInterface;
import com.travel_system.backend_app.model.dtos.InfobipSmsRequest;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

@Component
@ConditionalOnProperty(name = "sms-provider", havingValue = "infobip")
public class InfobipSmsSender implements SmsSenderInterface {
    private final Logger log = LoggerFactory.getLogger(InfobipSmsSender.class);

    private final RestClient infobipRestClient;
    private final SmsProperties smsProperties;

    public InfobipSmsSender(@Qualifier("infobipRestClient") RestClient infobipRestClient, SmsProperties smsProperties) {
        this.infobipRestClient = infobipRestClient;
        this.smsProperties = smsProperties;
    }

    @Override
    public void send(String toE164, String message) {
        // a infobip usa o formato internacional sem o "+"
        String to = toE164.startsWith("+") ? toE164.substring(1) : toE164;

        // monta o dto com as informações
        InfobipSmsRequest request = new InfobipSmsRequest(List.of(
                new InfobipSmsRequest.Message(
                        smsProperties.getSender(),
                        List.of(new InfobipSmsRequest.Destination(to)),
                        new InfobipSmsRequest.Content(message))));

        try {
            infobipRestClient.post()
                    .uri("/sms/3/messages")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // nunca registra o texto pq ele contém o código
            log.warn("[InfobipSmsSender] - falha no envio do SMS. status: {}, resposta: {}", e.getStatusCode(), e.getResponseBodyAsString());
        }
    }
}
