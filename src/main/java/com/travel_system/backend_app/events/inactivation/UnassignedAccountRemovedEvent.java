package com.travel_system.backend_app.events.inactivation;

// auditoria para contas que nunca entraram em um customer e foram removidas

import java.time.Instant;
import java.util.UUID;

public record UnassignedAccountRemovedEvent(UUID userAccountId, Instant removedAt) {
}
