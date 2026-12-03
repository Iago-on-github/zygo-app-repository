package com.travel_system.backend_app.events;

// evento para informar ao usuário que a sua senha foi modificado

import java.time.Instant;
import java.util.UUID;

public record PasswordChangedEvent(UUID userAccountId, String email, Instant passwordChangedAt) {
}
