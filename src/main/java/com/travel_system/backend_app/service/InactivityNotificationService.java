package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.constants.FrontRoutesConstants;
import com.travel_system.backend_app.events.inactivation.AccountAnonymizationWarningEvent;
import com.travel_system.backend_app.events.inactivation.AccountInactivatedEvent;
import com.travel_system.backend_app.events.inactivation.push_email.AccountInactivationWarningEvent;
import com.travel_system.backend_app.model.dtos.notifications.SystemPushNotificationCommandDTO;
import com.travel_system.backend_app.model.enums.Priority;
import com.travel_system.backend_app.model.enums.SystemNotificationAudience;
import com.travel_system.backend_app.projections.PersonalEntityDataView;
import com.travel_system.backend_app.utils.DateTimeFormats;
import com.travel_system.backend_app.utils.FirebaseNotificationSender;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@Component
public class InactivityNotificationService {

    private final FirebaseNotificationSender firebaseNotificationSender;

    private final DateTimeFormats dateTimeFormats;

    public InactivityNotificationService(FirebaseNotificationSender firebaseNotificationSender, DateTimeFormats dateTimeFormats) {
        this.firebaseNotificationSender = firebaseNotificationSender;
        this.dateTimeFormats = dateTimeFormats;
    }

    // notificação de aviso de inativação de conta
    public void sendAccountInactivationWarningToUser(AccountInactivationWarningEvent dto) {
        SystemNotificationAudience audience = SystemNotificationAudience.SPECIFIC_USER_ACCOUNT;

        String title = "Aviso de inativação de conta";
        String message = "A sua conta será desativada em: " + dto.inactivationDate() + ". Acesse o APP antes dessa data para evitar a desativação.";
        String link = String.valueOf(FrontRoutesConstants.LOGIN);

        Map<String, String> data = Map.of(
                "eventType", "INACTIVATION_WARNING",
                "userAccountId", dto.userAccountId().toString(),
                "inactivationAt", dto.inactivationDate().toString()
        );

        SystemPushNotificationCommandDTO user = new SystemPushNotificationCommandDTO(audience, null, null, null, null, dto.userAccountId(),  title, message, link, Priority.HIGH, data);

        firebaseNotificationSender.sendSystemNotification(user);

    }

    public void sendAccountInactivationToUser(AccountInactivatedEvent dto) {
        SystemNotificationAudience audience = SystemNotificationAudience.SPECIFIC_USER_ACCOUNT;

        String title = "Aviso de inativação automática do sistema";
        String message = "A sua conta foi inativada automaticamente pelo sistema por falta de acesso. Para reativa-la basta acessar o App. Se a conta não for reativada até "
                + dateTimeFormats.formatInstantDate(dto.anonymizationDate()) + " seus dados serão anonimizados e todos os registros pessoais serão apagados pelo sistema.";
        String link = String.valueOf(FrontRoutesConstants.LOGIN);

        Map<String, String> data = Map.of(
                "eventType", "INACTIVATION",
                "userAccountId", dto.userAccountId().toString(),
                "inactiveAt", dto.inactiveAt().toString()
        );

        SystemPushNotificationCommandDTO user = new SystemPushNotificationCommandDTO(audience, null, null, null, null, dto.userAccountId(),  title, message, link, Priority.HIGH, data);

        firebaseNotificationSender.sendSystemNotification(user);
    }

    public void sendAccountAnonymizationWarningToUser(AccountAnonymizationWarningEvent dto) {
        SystemNotificationAudience audience = SystemNotificationAudience.SPECIFIC_USER_ACCOUNT;

        String title = "Último aviso: seus dados serão removidos";
        String message = "Em " + dateTimeFormats.formatInstantDate(dto.anonymizationDate()) + " seus dados pessoais serão removidos definitivamente. Acesse o app para evitar.";
        String link = String.valueOf(FrontRoutesConstants.LOGIN);

        Map<String, String> data = Map.of(
                "eventType", "ANONYMIZATION_WARNING",
                "userAccountId", dto.userAccountId().toString(),
                "anonymizationAt", dto.anonymizationDate().toString()
        );

        SystemPushNotificationCommandDTO user = new SystemPushNotificationCommandDTO(audience, null, null, null, null, dto.userAccountId(),  title, message, link, Priority.HIGH, data);

        firebaseNotificationSender.sendSystemNotification(user);

    }

    /*
    * ADMINISTRADORES
    * */

    // notificação de aviso de inativação de conta para os administradores apenas quando é um motorista que sofreu o evento
    public void sendDriverAccountInactivationWarningToAdmins(AccountInactivationWarningEvent dto, PersonalEntityDataView driverPersonalData) {
        SystemNotificationAudience audience = SystemNotificationAudience.ALL_CUSTOMER_ADMINS;

        String title = "Aviso de inativação de conta do motorista";
        String message = "A conta do motorista: " + driverPersonalData.getName() + " " + driverPersonalData.getLastName() + " será desativada em " + dto.inactivationDate() + ". Acesse o painel de gerenciamento de motoristas para mais informações.";
        String link = String.valueOf(FrontRoutesConstants.ADMIN_DRIVERS);

        Map<String, String> data = Map.of(
                "eventType", "DRIVER_INACTIVATION_WARNING",
                "userAccountId", dto.userAccountId().toString(),
                "inactivationAt", dto.inactivationDate().toString()
        );

        SystemPushNotificationCommandDTO user = new SystemPushNotificationCommandDTO(audience, dto.customerId(), null, null, null, dto.userAccountId(),  title, message, link, Priority.HIGH, data);

        firebaseNotificationSender.sendSystemNotification(user);
    }

    // aviso de inativação de conta pelo sistema para os admins apenas qunado é um motorista que sofreu o evento
    public void sendDriverAccountInactivationToAdmins(AccountInactivatedEvent dto, PersonalEntityDataView driverPersonalData) {
        SystemNotificationAudience audience = SystemNotificationAudience.ALL_CUSTOMER_ADMINS;

        String title = "Aviso de inativação automática de motorista";
        String message = "A conta do motorista: " + driverPersonalData.getName() + " " + driverPersonalData.getLastName() + " foi inativada pelo sistema. Se a conta não for reativada até " + dateTimeFormats.formatInstantDate(dto.anonymizationDate()) + " os dados serão anonimizados pelo sistema.";
        String link = String.valueOf(FrontRoutesConstants.ADMIN_DRIVERS);

        Map<String, String> data = Map.of(
                "eventType", "DRIVER_INACTIVATION",
                "userAccountId", dto.userAccountId().toString(),
                "anonymizationAt", dto.anonymizationDate().toString()
        );

        SystemPushNotificationCommandDTO user = new SystemPushNotificationCommandDTO(audience, dto.customerId(), null, null, null, dto.userAccountId(),  title, message, link, Priority.HIGH, data);

        firebaseNotificationSender.sendSystemNotification(user);
    }

}
