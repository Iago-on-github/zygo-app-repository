package com.travel_system.backend_app.events;


import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomerActivateEvent(
        UUID customerId,
        List<UUID> userIds,
        String customerContactEmail,
        boolean usersAlreadyUnlinked,
        Instant reactivateAt) {
}
