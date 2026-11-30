package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.constants.FrontRoutesConstants;
import com.travel_system.backend_app.events.MinorResponsibleWarningEvent;
import com.travel_system.backend_app.model.dtos.notifications.SystemPushNotificationCommandDTO;
import com.travel_system.backend_app.model.enums.MinorResponsibleWarningStage;
import com.travel_system.backend_app.model.enums.Priority;
import com.travel_system.backend_app.model.enums.SystemNotificationAudience;
import com.travel_system.backend_app.utils.DateTimeFormats;
import com.travel_system.backend_app.utils.FirebaseNotificationSender;
import org.springframework.stereotype.Service;

import java.util.Map;

import static org.flywaydb.core.internal.configuration.ConfigUtils.CONFIGURATIONS;

@Service
public class CustomerRequirementsNotificationService {

    private final FirebaseNotificationSender firebaseNotificationSender;

    private final DateTimeFormats dateTimeFormats;

    public CustomerRequirementsNotificationService(FirebaseNotificationSender firebaseNotificationSender, DateTimeFormats dateTimeFormats) {
        this.firebaseNotificationSender = firebaseNotificationSender;
        this.dateTimeFormats = dateTimeFormats;
    }

    public void sendMinorWarningAboutResponsibleRequirement(MinorResponsibleWarningEvent dto) {
        SystemNotificationAudience specificUserAccount = SystemNotificationAudience.SPECIFIC_USER_ACCOUNT;

        System.out.println("studentId DBG: " + dto.studentId());

        String title = null;
        String message = null;
        String eventType = "no_source_event_type_err";
        Priority priority = Priority.NORMAL;

        switch (dto.minorResponsibleWarningStage()) {
            case STARTED -> {
                title = "Vincule um responsável";
                message = "Para continuar participando das viagens, vincule um responsável à sua conta até " + dateTimeFormats.localDateFormat(dto.minorResponsibleWarnedLimitDate());

                eventType = "MINOR_RESPONSIBLE_REQUIRED";
            }

            case BEFORE_BLOCK -> {
                title = "Faltam poucos dias";
                message = "Sem um responsável vinculado, você não poderá entrar em viagens a partir de " + dateTimeFormats.localDateFormat(dto.minorResponsibleWarnedLimitDate().plusDays(1));

                eventType = "MINOR_RESPONSIBLE_BLOCK_SOON";

                priority = Priority.HIGH;
            }
        }

        String link = String.valueOf(FrontRoutesConstants.CONFIGURATIONS);

        Map<String, String> data = Map.of(
                "eventType", eventType,
                "limitDate", dateTimeFormats.localDateFormat(dto.minorResponsibleWarnedLimitDate())
        );

        SystemPushNotificationCommandDTO command = new SystemPushNotificationCommandDTO(specificUserAccount, null, null, null, null, dto.userAccountId(), title, message, link, priority, data);

        firebaseNotificationSender.sendSystemNotification(command);
    }

}
