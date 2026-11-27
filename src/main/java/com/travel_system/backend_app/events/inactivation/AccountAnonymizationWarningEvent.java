package com.travel_system.backend_app.events.inactivation;

// responsável pelo lembrete de aviso de anonimacação

import com.travel_system.backend_app.model.enums.UserAccountType;

import java.time.Instant;
import java.util.UUID;

public record AccountAnonymizationWarningEvent(UUID userAccountId, UserAccountType type, UUID customerId, Instant anonymizationDate) {
}
