package com.travel_system.backend_app.events;

import java.util.List;
import java.util.UUID;

public record CloseOpenRabbitMQConnectionsEvent(
        UUID customerId,
        List<UUID> driverIds,
        List<UUID> studentIds
) {
}
