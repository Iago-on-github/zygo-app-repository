package com.travel_system.backend_app.listeners.inactivation;

import com.travel_system.backend_app.events.inactivation.push_email.AccountInactivationWarningEvent;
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
public class AccountInactivationWarningListener {
    private final Logger log = LoggerFactory.getLogger(AccountInactivationWarningListener.class);

    private final UserAccountRepository userAccountRepository;
    private final DriverRepository driverRepository;

    private final InactivityNotificationService inactivityNotificationService;
    private final EmailService emailService;

    public AccountInactivationWarningListener(UserAccountRepository userAccountRepository, DriverRepository driverRepository, InactivityNotificationService inactivityNotificationService, EmailService emailService) {
        this.userAccountRepository = userAccountRepository;
        this.driverRepository = driverRepository;
        this.inactivityNotificationService = inactivityNotificationService;
        this.emailService = emailService;
    }

    /*
    * envia o primeiro warning de inativação de conta via email para o usuário
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("emailInactivationTaskExecutor")
    public void sendAccountInactivationWarningNotifications(AccountInactivationWarningEvent event) {
        UserAccount userAccount = userAccountRepository.findById(event.userAccountId()).orElse(null);

        // caso não encontre registra logging e deixa seguir
        if (userAccount == null) {
            log.warn("[sendAccountInactivationWarningNotifications] - user não encontrado com o id: {}", event.userAccountId());
            return;
        }

        // se a conta tiver registro de atividade ou o registro de atividade armazenado não for igual a do view
        // retorna direto, significa que houve reativação
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(event.lastActivityAt())) {
            return;
        }

        // envia email
        try {
            emailService.sendAccountInactivationWarningToUser(userAccount.getEmail(), event.inactivationDate());

        } catch (Exception e) {
            log.warn("[sendAccountInactivationWarningToUser] - Falha ao enviar email de aviso de inativação. UserId: {}. Erro: {}", userAccount.getId(), e.getMessage(), e);
        }

        // se for motorista, envia para os administradores
        if (event.type() == UserAccountType.DRIVER) {
            try {
                driverRepository.getNameAndLastNameByUserAccountId(userAccount.getId())
                        .ifPresent(driver -> inactivityNotificationService.sendDriverAccountInactivationWarningToAdmins(event, driver));

            } catch (Exception e) {
                log.warn("[sendDriverAccountInactivationWarningToAdmins] - Falha ao notificar administradores sobre inativação do motorista. UserId: {}. Erro: {}",
                        userAccount.getId(), e.getMessage(), e);
            }
        }

        // Envia notificação para o próprio usuário
        try {
            inactivityNotificationService.sendAccountInactivationWarningToUser(event);
        } catch (Exception e) {
            log.warn("[sendAccountInactivationWarningToUser] - Falha ao enviar notificação de inativação ao usuário. UserId: {}. Erro: {}", userAccount.getId(), e.getMessage(), e);
        }

    }
}
