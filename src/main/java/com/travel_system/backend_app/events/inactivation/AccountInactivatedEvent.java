package com.travel_system.backend_app.events.inactivation;

// lembrete de inativação de conta realizada

import com.travel_system.backend_app.model.enums.UserAccountType;

import java.time.Instant;
import java.util.UUID;

public record AccountInactivatedEvent(UUID userAccountId, UserAccountType type, UUID customerId, UUID ownerId, Instant inactiveAt, Instant anonymizationDate) {
}
