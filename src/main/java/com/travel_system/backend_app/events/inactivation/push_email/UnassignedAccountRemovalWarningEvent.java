package com.travel_system.backend_app.events.inactivation.push_email;

// responsável por enviar lembrete de remoção de conta unassigned via email 03 dias antes

import com.travel_system.backend_app.model.UserAccount;

import java.time.Instant;
import java.util.UUID;

public record UnassignedAccountRemovalWarningEvent(UUID userAccountId, Instant removalDate) {
}
