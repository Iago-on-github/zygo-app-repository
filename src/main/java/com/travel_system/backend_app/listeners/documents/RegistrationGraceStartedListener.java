package com.travel_system.backend_app.listeners.documents;

import com.travel_system.backend_app.events.documents.RegistrationGraceStartedEvent;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;
import com.travel_system.backend_app.resolvers.OwnerRecipientResolver;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import com.travel_system.backend_app.service.EmailService;
import com.travel_system.backend_app.service.RegistrationDocumentNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Component
public class RegistrationGraceStartedListener {
    private final Logger log = LoggerFactory.getLogger(RegistrationGraceStartedListener.class);

    private final RegistrationDocumentNotificationService registrationDocumentNotificationService;
    private final EmailService emailService;
    private final OwnerRecipientResolver ownerRecipientResolver;
    private final UserProfileResolver userProfileResolver;

    public RegistrationGraceStartedListener(RegistrationDocumentNotificationService registrationDocumentNotificationService, EmailService emailService, OwnerRecipientResolver ownerRecipientResolver, UserProfileResolver userProfileResolver) {
        this.registrationDocumentNotificationService = registrationDocumentNotificationService;
        this.emailService = emailService;
        this.ownerRecipientResolver = ownerRecipientResolver;
        this.userProfileResolver = userProfileResolver;
    }

    /*
    * envia notificações e email informando a quantidade de dias toleráveis para envio após o fechamento do período fixo
    *
    * se a matrícula ativa envia notificação, se não, envia email para o user e, se for menor, para o responsável
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("documentNotificationTaskExecutor")
    public void notifyOwnerWhenGracePeriodStarted(RegistrationGraceStartedEvent event) {
        if (event.status() == TransportRegistrationStatus.ACTIVE) {
            sendSafely(
                    "sendNotifyOwnerWhenGracePeriodStarted",
                    event.owner().id(),
                    () -> registrationDocumentNotificationService.sendNotifyOwnerWhenGracePeriodStarted(event)
            );
        }

        // se for inativo manda email, se o owner for um menor manda para o responsável também
        if (event.status() == TransportRegistrationStatus.INACTIVE) {
            String ownerEmail = userProfileResolver.getOwnerEmail(event.owner());

            sendSafely(
                    "sendRegistrationGracePeriodStarted",
                    event.owner().id(),
                    () -> emailService.sendRegistrationGracePeriodStarted(ownerEmail, event.termEnd(), event.graceEnd())
            );

            // responsável, em caso de menor
            ownerRecipientResolver.resolveMinorResponsible(event.owner())
                    .ifPresent(contact -> {
                        sendSafely(
                                "",
                                event.owner().id(),
                                () -> emailService.sendRegistrationGracePeriodStartedToResponsible(contact.responsibleEmail(), contact.studentName(), event.termEnd(), event.graceEnd())
                        );
                    });
        }
    }


    // executa um envio isolado via try catch, lidando com falhas gerando apenas um log e não interrompendo os próximos envios
    private void sendSafely(String contextName, UUID ownerId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[{}] falha no envio para o titular {}: {} ", contextName, ownerId, e.getMessage(), e);
        }
    }
}
