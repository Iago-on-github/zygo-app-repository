package com.travel_system.backend_app.events.documents;

import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;

import java.time.LocalDate;
import java.util.UUID;

/*
* evento para enviar notificações e emails informando a
* quantidade de dias toleráveis para envio após fechamento do período
* */

public record RegistrationGraceStartedEvent(
        UUID registrationId,
        TransportRegistrationStatus status,
        UUID customerId,
        OwnerBuilt owner,
        LocalDate termEnd,
        LocalDate graceEnd
) {
}
