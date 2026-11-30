package com.travel_system.backend_app.events.documents;

import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;
import java.util.UUID;

/*
* matrícula próxima a expirar
* */

public record RegistrationExpiringEvent(
        UUID registrationId,
        TransportRegistrationStatus status,
        UUID customerId,
        OwnerBuilt owner,
        LocalDate termEnd,
        long daysLeft,
        boolean hasDraftRenewal
) {
}
