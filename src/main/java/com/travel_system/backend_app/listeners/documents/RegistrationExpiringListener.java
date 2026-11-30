package com.travel_system.backend_app.listeners.documents;

import com.travel_system.backend_app.events.documents.RegistrationExpiringEvent;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.OwnerType;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;
import com.travel_system.backend_app.resolvers.OwnerRecipientResolver;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import com.travel_system.backend_app.service.EmailService;
import com.travel_system.backend_app.service.RegistrationDocumentNotificationService;
import org.apache.commons.collections4.functors.ExceptionPredicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Component
public class RegistrationExpiringListener {
    private final Logger log = LoggerFactory.getLogger(RegistrationExpiringListener.class);

    private final RegistrationDocumentNotificationService registrationDocumentNotificationService;
    private final EmailService emailService;
    private final UserProfileResolver userProfileResolver;
    private final OwnerRecipientResolver ownerRecipientResolver;

    public RegistrationExpiringListener(RegistrationDocumentNotificationService registrationDocumentNotificationService, EmailService emailService, UserProfileResolver userProfileResolver, OwnerRecipientResolver ownerRecipientResolver) {
        this.registrationDocumentNotificationService = registrationDocumentNotificationService;
        this.emailService = emailService;
        this.userProfileResolver = userProfileResolver;
        this.ownerRecipientResolver = ownerRecipientResolver;
    }

    /*
    * envia email e notificações informando sobre a expiração da matrícula
    *
    * users com conta inativa são avisados apenas por email
    * os responsáveis por estudantes menores de idade tbm recebem o aviso
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("documentNotificationTaskExecutor")
    public void notifyOwnerWhenRegistrationExpiring(RegistrationExpiringEvent event) {
        if (event.status() == TransportRegistrationStatus.ACTIVE) {
            sendSafely(
                    "sendNotifyOwnerWhenRegistrationExpiring",
                    event.owner().id(),
                    () -> registrationDocumentNotificationService.sendNotifyOwnerWhenRegistrationExpiring(event)
            );
        }

        // se for inativo envia email
        if (event.status() == TransportRegistrationStatus.INACTIVE) {
            String ownerEmail = userProfileResolver.getOwnerEmail(event.owner());

            sendSafely(
                    "sendRegistrationExpiring",
                    event.owner().id(),
                    () -> emailService.sendRegistrationExpiring(ownerEmail, event.termEnd(), event.daysLeft())
            );

            // se for aluno menor com responsáveis
            ownerRecipientResolver.resolveMinorResponsible(event.owner())
                    .ifPresent(contact -> {
                        sendSafely(
                                "",
                                event.owner().id(),
                                () -> emailService.sendRegistrationExpiringToResponsible(contact.responsibleEmail(), contact.studentName(), event.termEnd(), event.daysLeft())
                        );
                    });
        }
    }

    // executa um envio isolado via try catch, lidando com falhas gerando apenas um log e não interrompendo os próximos envios
    public void sendSafely(String contextName, UUID ownerId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[{}] - falha no envio para o titular {}: {}", contextName, ownerId, e.getMessage(), e);
        }
    }

}
