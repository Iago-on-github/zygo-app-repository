package com.travel_system.backend_app.listeners.send_emails;

import com.travel_system.backend_app.events.CustomerActivateEvent;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Component
public class CustomerActivateListener {
    private final Logger log = LoggerFactory.getLogger(CustomerActivateListener.class);

    private final UserAccountRepository userAccountRepository;

    private final EmailService emailService;

    public CustomerActivateListener(UserAccountRepository userAccountRepository, EmailService emailService) {
        this.userAccountRepository = userAccountRepository;
        this.emailService = emailService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("sendCustomerChangeStatusEmailTaskExecutor")
    public void sendActivateCustomerEmailInfo(CustomerActivateEvent event) {
        /*
         * com desativação posterior (passou do período de 7d) manda email personalizado oferecendo suporte para nova implementação
         * dos dados que foram deletados
         * */
        if (event.usersAlreadyUnlinked()) {
            sendSafely(event.customerId(), () -> emailService.sendCustomerReactivateEmailToCustomer(event.customerContactEmail(), event.reactivateAt()));

            return;
        }

        // manda para o customer confirmando a reativação dentro do prazo de 7d
        sendSafely(event.customerId(), () -> emailService.sendCustomerReactivateEmailToCustomerWithoutDeactivateBefore(event.customerContactEmail(), event.reactivateAt()));


        userAccountRepository.findAllById(event.userIds()).forEach(userAccount -> {
            if (userAccount == null || userAccount.getUserAccountType() == UserAccountType.UNASSIGNED) {
                return;
            }

            // manda para os usuários
            sendSafely(event.customerId(), () -> emailService.sendCustomerReactivateEmailToUsers(userAccount.getEmail(), event.customerContactEmail(), event.reactivateAt()));
        });

    }

    private void sendSafely(UUID customerId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[sendActivateCustomerEmailInfo] - ocorreu um erro durante o email do envio para o customer {}, cause: {} ", customerId, e.getMessage());
        }
    }

}
