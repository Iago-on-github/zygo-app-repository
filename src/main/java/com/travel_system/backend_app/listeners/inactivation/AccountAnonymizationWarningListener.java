package com.travel_system.backend_app.listeners.inactivation;

import com.travel_system.backend_app.events.inactivation.AccountAnonymizationWarningEvent;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.DriverRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.EmailService;
import com.travel_system.backend_app.service.InactivityNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AccountAnonymizationWarningListener {
    private final Logger log = LoggerFactory.getLogger(AccountAnonymizationWarningListener.class);

    private final UserAccountRepository userAccountRepository;
    private final DriverRepository driverRepository;

    private final InactivityNotificationService inactivityNotificationService;
    private final EmailService emailService;

    public AccountAnonymizationWarningListener(UserAccountRepository userAccountRepository, DriverRepository driverRepository, InactivityNotificationService inactivityNotificationService, EmailService emailService) {
        this.userAccountRepository = userAccountRepository;
        this.driverRepository = driverRepository;
        this.inactivityNotificationService = inactivityNotificationService;
        this.emailService = emailService;
    }

    /*
    * envia para o usuário (e admins caso seja motorista) notificações sobre a anonimação das suas contas
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("emailInactivationTaskExecutor")
    public void sendAccountAnonymizationWarningNotifications(AccountAnonymizationWarningEvent event) {
        UserAccount userAccount = userAccountRepository.findById(event.userAccountId()).orElse(null);

        // caso não encontre registra logging e deixa seguir
        if (userAccount == null) {
            log.warn("[sendAccountAnonymizationWarningNotifications] - user não encontrado com o id: {}", event.userAccountId());
            return;
        }

        // verifica se houve reativação durante o processo
        if (userAccount.getInactiveAt() == null) {
            return;
        }

        // envia email para o user em si
        try {
            emailService.sendAccountAnonymizationWarningToUser(userAccount.getEmail(), event.anonymizationDate());
        } catch (Exception e) {
            log.warn("[sendAccountAnonymizationWarningToUser] - aconteceu um erro durante o envio de email para o user: {}, cause: {}", userAccount.getId(), e.getMessage());
        }

        // envia notificação para o user em si
        try {
            inactivityNotificationService.sendAccountAnonymizationWarningToUser(event);
        } catch (Exception e) {
            log.warn("[sendAccountAnonymizationWarningToUser] - aconteceu um erro durante o envio da notificação para o usuário: {}, cause: {}", userAccount.getId(), e.getMessage());
        }
    }

}
