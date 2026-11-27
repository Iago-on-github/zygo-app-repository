package com.travel_system.backend_app.listeners.inactivation;

import com.travel_system.backend_app.events.inactivation.AccountInactivatedEvent;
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
public class AccountInactivatedListener {
    private final Logger log = LoggerFactory.getLogger(AccountInactivatedListener.class);

    private final UserAccountRepository userAccountRepository;
    private final DriverRepository driverRepository;

    private final InactivityNotificationService inactivityNotificationService;
    private final EmailService emailService;

    public AccountInactivatedListener(UserAccountRepository userAccountRepository, DriverRepository driverRepository, InactivityNotificationService inactivityNotificationService, EmailService emailService) {
        this.userAccountRepository = userAccountRepository;
        this.driverRepository = driverRepository;
        this.inactivityNotificationService = inactivityNotificationService;
        this.emailService = emailService;
    }

    /*
    * aviso da ação do sistema na inativação da conta
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("emailInactivationTaskExecutor")
    public void sendAccountInactivationNotifications(AccountInactivatedEvent event) {
        UserAccount userAccount = userAccountRepository.findById(event.userAccountId()).orElse(null);

        if (userAccount == null) {
            log.warn("[sendAccountInactivationNotifications] - user não encontrado com o id: {}", event.userAccountId());
            return;
        }

        // se o inactiveAt for null significa que o usuário teve alguma atividade entre o período do commit e o envio final
        if (userAccount.getInactiveAt() == null) {
            return;
        }

        // email para o usuário
        try {
            emailService.sendAccountInactivationBySystemAlert(userAccount.getEmail(), event.anonymizationDate());

        } catch (Exception e) {
            log.warn("[sendAccountInactivationBySystemAlert] - ocorreu um erro durante o processo de envio de email para o usuário: {}, cause: {}", event.userAccountId(), e.getMessage() );

        }

        // caso seja motorista, manda para notificação para o administrador tbm
        if (event.type() == UserAccountType.DRIVER) {
            try {
                driverRepository.getNameAndLastNameByUserAccountId(userAccount.getId())
                        .ifPresent(driver -> inactivityNotificationService.sendDriverAccountInactivationToAdmins(event, driver));

            } catch (Exception e) {
                log.warn("[sendDriverAccountInactivationToAdmins] - ocorreu um erro durante o processo de envio de notificação para os administradores: cause: {}", e.getMessage() );
            }
        }

        // envia notificação para o usuário em si
        try {
            log.info("[event debugger] - event: {}", event);

            inactivityNotificationService.sendAccountInactivationToUser(event);
        } catch (Exception e) {
            log.warn("[sendAccountInactivationToUser] - ocorreu um erro durante o processo de envio de notificação para o usuário: {}, cause: {}", userAccount.getId(), e.getMessage() );
        }

    }
}
