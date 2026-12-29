package com.travel_system.backend_app.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CustomerDeactivatedEvent(
        UUID customerId,
        List<UUID> userIds,
        Instant unlinkAt) {
}
