package com.travel_system.backend_app.events.inactivation;

/*
* evento de auditoria das anonimações
* */

import java.time.Instant;
import java.util.UUID;

public record AccountAnonymizedEvent(UUID userAccountId, Instant anonymizedAt) {
}
