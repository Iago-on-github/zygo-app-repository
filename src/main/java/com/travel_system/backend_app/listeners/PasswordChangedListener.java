package com.travel_system.backend_app.listeners;

import com.travel_system.backend_app.events.PasswordChangedEvent;
import com.travel_system.backend_app.model.dtos.security.PasswordRecoveryResetDTO;
import com.travel_system.backend_app.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class PasswordChangedListener {
    private final Logger log = LoggerFactory.getLogger(PasswordChangedListener.class);

    private final EmailService emailService;

    public PasswordChangedListener(EmailService emailService) {
        this.emailService = emailService;
    }
    /*
    * envia ao usuário um alerta via email que a sua senha foi alterada via recuperação de senha
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("recoveryPasswordTaskExecutor")
    public void sendPasswordChangeEmail(PasswordChangedEvent event) {
        try {
            emailService.sendPasswordChangedToUser(event.email(), event.passwordChangedAt());
        } catch (Exception e) {
            log.warn("[sendPasswordChangedToUser] - ocorreu um erro durante o envio de email para o usuário: {}, cause: {}", event.userAccountId(), e.getMessage(), e);
        }
    }
}
