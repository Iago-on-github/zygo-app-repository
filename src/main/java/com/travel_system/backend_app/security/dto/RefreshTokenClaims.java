package com.travel_system.backend_app.security.dto;

// centraliza as claims do token de refresh

import java.util.UUID;

public record RefreshTokenClaims(UUID userAccountId, UUID jti, UUID sessionId) {
}
