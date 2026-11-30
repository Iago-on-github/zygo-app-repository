package com.travel_system.backend_app.events.documents;

import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;

import java.time.LocalDate;
import java.util.UUID;

/*
* evento de aviso de bloqueio da matrícula
* */

public record RegistrationBlockWarningEvent(
        UUID registrationId,
        UUID customerId,
        TransportRegistrationStatus status,
        OwnerBuilt ownerBuilt,
        String registrationNumber,
        LocalDate graceEnd,
        boolean notifyOwner,
        boolean notifyAdmin
) {
}
