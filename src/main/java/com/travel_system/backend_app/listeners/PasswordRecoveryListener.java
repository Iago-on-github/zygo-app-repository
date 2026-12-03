package com.travel_system.backend_app.listeners;

import com.travel_system.backend_app.events.PasswordRecoveryEvent;
import com.travel_system.backend_app.interfaces.SmsSenderInterface;
import com.travel_system.backend_app.model.enums.Channel;
import com.travel_system.backend_app.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
public class PasswordRecoveryListener {
    private final Logger log = LoggerFactory.getLogger(PasswordRecoveryListener.class);

    private final EmailService emailService;
    private final SmsSenderInterface sendMSM;

    public PasswordRecoveryListener(EmailService emailService, SmsSenderInterface sendMSM) {
        this.emailService = emailService;
        this.sendMSM = sendMSM;
    }

    /*
    * aqui nao roda after commit pq nao tem transação
    * */

    @EventListener
    @Async("recoveryPasswordTaskExecutor")
    public void sendRecoveryPasswordCode(PasswordRecoveryEvent event) {
        log.info("[sendRecoveryPasswordCode] bateu no listener: {}", event);
        switch (event.channel()) {
            case EMAIL -> {
                sendSafely(
                        "sendRecoveryCode",
                        event.channel(),
                        event.userAccountId(),
                        () -> emailService.sendRecoveryCode(event.destination(), event.code(), event.totalCodeTtl().toMinutes()));
            }
            case SMS -> {
                sendSafely(
                        "sendSms",
                        event.channel(),
                        event.userAccountId(),
                        () -> sendMSM.send(event.destination(), buildSmsMessage(event.code(), event.totalCodeTtl()))
                );
            }
        }
    }

    private void sendSafely(String contextName, Channel channel, UUID userAccountId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[{}] - ocorreu um erro durante o envio do {} para a conta: {}, cause: {}", contextName, channel, userAccountId, e.getMessage());
        }
    }

    private String buildSmsMessage(String code, Duration totalCodeTtl) {
        return "Zyggo informa: seu codigo para recuperacao de senha: " + code + ". Valido por: " + totalCodeTtl.toMinutes() + " minutos. Nao compartilhe.";
    }
}
