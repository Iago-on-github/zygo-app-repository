package com.travel_system.backend_app.security.dto;

// centraliza os dtos de response com os tokens e deixa a responsabilidade de montar cada um pelo service de auth

import java.time.Instant;

public record IssuedTokens(String accessToken, Instant accessExpiresAt, String refreshToken, Instant refreshExpiresAt, Instant issuedAt) {
}
