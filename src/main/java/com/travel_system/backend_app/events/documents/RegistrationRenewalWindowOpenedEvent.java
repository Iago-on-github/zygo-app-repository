package com.travel_system.backend_app.events.documents;

import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.TransportRegistrationStatus;

import java.time.LocalDate;
import java.util.UUID;

public record RegistrationRenewalWindowOpenedEvent(
        UUID registrationId,
        TransportRegistrationStatus registrationStatus,
        UUID customerId,
        OwnerBuilt owner,
        LocalDate termEnd
) {
}
