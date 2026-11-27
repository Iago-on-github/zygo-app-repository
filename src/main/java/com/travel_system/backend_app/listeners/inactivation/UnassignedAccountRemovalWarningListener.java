package com.travel_system.backend_app.listeners.inactivation;

import com.travel_system.backend_app.events.inactivation.push_email.UnassignedAccountRemovalWarningEvent;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.InactivityStage;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class UnassignedAccountRemovalWarningListener {
    private final Logger log = LoggerFactory.getLogger(UnassignedAccountRemovalWarningListener.class);

    private final UserAccountRepository userAccountRepository;

    private final EmailService emailService;

    public UnassignedAccountRemovalWarningListener(UserAccountRepository userAccountRepository, EmailService emailService) {
        this.userAccountRepository = userAccountRepository;
        this.emailService = emailService;
    }

    /*
    * responsável por enviar email de lembrete de remoção de conta 3d antes da ação
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("emailInactivationTaskExecutor")
    public void sendAccountRemovalWarningNotifications(UnassignedAccountRemovalWarningEvent event) {
        UserAccount userAccount = userAccountRepository.findById(event.userAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se o state não é mais de aviso de remoção não continua
        if (userAccount.getInactivityState() != InactivityStage.REMOVAL_WARNED) {
            return;
        }

        try {
            emailService.sendAccountRemovalWarningToUser(userAccount.getEmail(), event.removalDate());
        } catch (Exception e) {
            log.warn("[sendAccountRemovalWarningToUser] - ocorreu um erro durante o envio de email para o user: {}, cause: {}", userAccount.getId(), e.getMessage());
        }
    }
}
