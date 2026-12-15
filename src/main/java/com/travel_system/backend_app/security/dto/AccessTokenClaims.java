package com.travel_system.backend_app.security.dto;

// centraliza as claims do token de acesso

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AccessTokenClaims(UUID userAccountId, List<String> roles, UUID customerId, UUID sessionId, Instant issuedAt) {
}
