package com.travel_system.backend_app.events.inactivation.push_email;

// responsável pelos lembretes de inativação da conta

import com.travel_system.backend_app.model.enums.UserAccountType;

import java.time.Instant;
import java.util.UUID;

public record AccountInactivationWarningEvent(UUID userAccountId, UserAccountType type, UUID customerId, Instant lastActivityAt, Instant inactivationDate) {
}
