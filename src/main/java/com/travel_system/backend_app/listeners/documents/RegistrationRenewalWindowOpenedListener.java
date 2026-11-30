package com.travel_system.backend_app.listeners.documents;

import com.travel_system.backend_app.events.documents.RegistrationRenewalWindowOpenedEvent;
import com.travel_system.backend_app.model.dtos.MinorResponsibleContact;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;
import com.travel_system.backend_app.repository.ResponsibleAdultRepository;
import com.travel_system.backend_app.repository.StudentRepository;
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

import java.util.Optional;
import java.util.UUID;

@Component
public class RegistrationRenewalWindowOpenedListener {
    private final Logger log = LoggerFactory.getLogger(RegistrationRenewalWindowOpenedListener.class);

    private final RegistrationDocumentNotificationService registrationDocumentNotificationService;
    private final EmailService emailService;
    private final UserProfileResolver userProfileResolver;
    private final OwnerRecipientResolver ownerRecipientResolver;

    public RegistrationRenewalWindowOpenedListener(ResponsibleAdultRepository responsibleAdultRepository, RegistrationDocumentNotificationService registrationDocumentNotificationService, EmailService emailService, UserProfileResolver userProfileResolver, OwnerRecipientResolver ownerRecipientResolver, StudentRepository studentRepository, OwnerRecipientResolver ownerRecipientResolver1) {
        this.userProfileResolver = userProfileResolver;
        this.registrationDocumentNotificationService = registrationDocumentNotificationService;
        this.emailService = emailService;
        this.ownerRecipientResolver = ownerRecipientResolver1;
    }

    /*
     * envia email e notificações para informar que a janela de renovação está aberta
     *
     * se o user for um menor de idade, os responsáveis também recebem email
     *
     * para usuários inativos envia email informando
     * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("documentNotificationTaskExecutor")
    public void notifyOwnerWhenRenewalWindowHasOpened(RegistrationRenewalWindowOpenedEvent event) {
        if (event.registrationStatus() == TransportRegistrationStatus.ACTIVE) {
            sendSafely(
                    "sendNotifyOwnerWhenRenewalWindowOpened",
                    event.owner().id(),
                    () -> registrationDocumentNotificationService.sendNotifyOwnerWhenRenewalWindowOpened(event));
        }

        if (event.registrationStatus() == TransportRegistrationStatus.INACTIVE) {
            String ownerEmail = userProfileResolver.getOwnerEmail(event.owner());

            sendSafely("sendRegistrationRenewalWindowOpened", event.owner().id(), () -> emailService.sendRegistrationRenewalWindowOpened(ownerEmail, event.termEnd()));

            // se for um estudante, verifica a possibilidade de ser menor de idade
            // e envia para os responsáveis também
            ownerRecipientResolver.resolveMinorResponsible(event.owner())
                    .ifPresent(contact -> sendSafely("renewalWindowOpened", event.owner().id(),
                            () -> emailService.sendRegistrationRenewalWindowOpenedToResponsible(
                                    contact.responsibleEmail(), contact.studentName(), event.termEnd())));

        }
    }

    // executa um envio isolado via try catch, lidando com falhas gerando apenas um log e não interrompendo os próximos envios
    private void sendSafely(String contextName, UUID ownerId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[{}] - falha no envio para o titular {}: {}", contextName, ownerId, e.getMessage(), e);
        }
    }

}
