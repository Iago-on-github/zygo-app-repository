package com.travel_system.backend_app.listeners.documents;

import com.travel_system.backend_app.events.documents.RegistrationBlockWarningEvent;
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

import java.time.LocalDate;
import java.util.UUID;

@Component
public class RegistrationBlockWarningListener {
    private final Logger log = LoggerFactory.getLogger(RegistrationBlockWarningListener.class);

    private final RegistrationDocumentNotificationService registrationDocumentNotificationService;
    private final UserProfileResolver userProfileResolver;
    private final EmailService emailService;
    private final OwnerRecipientResolver ownerRecipientResolver;

    public RegistrationBlockWarningListener(RegistrationDocumentNotificationService registrationDocumentNotificationService, UserProfileResolver userProfileResolver, EmailService emailService, OwnerRecipientResolver ownerRecipientResolver) {
        this.registrationDocumentNotificationService = registrationDocumentNotificationService;
        this.userProfileResolver = userProfileResolver;
        this.emailService = emailService;
        this.ownerRecipientResolver = ownerRecipientResolver;
    }

    /*
    * envia notificações ou emails para o user referente ao bloqueio da sua matrícula
    *
    * caso esteja inativo, envia via email
    * se for menor, envia p/ o responsável também
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("documentNotificationTaskExecutor")
    public void notifyAdminOrOwnerWhenBlockWarning(RegistrationBlockWarningEvent event) {
        if (event.status() == TransportRegistrationStatus.ACTIVE) {
            // user
            sendSafely(
                    "sendNotifyOwnerWhenRegistrationInBlockWarningDays",
                    event.ownerBuilt().id(),
                    () -> registrationDocumentNotificationService.sendNotifyOwnerWhenRegistrationInBlockWarningDays(event)
            );
        }

        if (event.notifyAdmin()) {
            // envia ao administrador
            sendSafely(
                    "sendNotifyAdminWhenRegistrationBlockWarningDays",
                    event.ownerBuilt().id(),
                    () -> registrationDocumentNotificationService.sendNotifyAdminWhenRegistrationBlockWarningDays(event)
            );
        }

        // se for inativo envia para o user apenas
        // caso seja aluno menor, tmb envia para o responsável
        if (event.notifyOwner()) {
            if (event.status() == TransportRegistrationStatus.ACTIVE) {
                String ownerEmail = userProfileResolver.getOwnerEmail(event.ownerBuilt());

                sendSafely(
                        "sendRegistrationBlockWarning",
                        event.ownerBuilt().id(),
                        () -> emailService.sendRegistrationBlockWarning(ownerEmail, event.registrationNumber(), event.graceEnd())

                );
            } else if (event.status() == TransportRegistrationStatus.INACTIVE) {
                // envia para os responsáveis dos estudantes
                ownerRecipientResolver.resolveMinorResponsible(event.ownerBuilt())
                        .ifPresent(contact -> {
                            sendSafely(
                                    "sendRegistrationBlockWarningToResponsible",
                                    event.ownerBuilt().id(),
                                    () -> emailService.sendRegistrationBlockWarningToResponsible(contact.responsibleEmail(), contact.studentName(), event.registrationNumber(), event.graceEnd())
                            );
                        });
            }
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
