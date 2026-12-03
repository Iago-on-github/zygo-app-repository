package com.travel_system.backend_app.model.dtos.security;

// devolve o token que permite o reset de senha e o tempo válido para ele
public record PasswordRecoveryResponseDTO(String resetToken, long expiresInMinutes) {
}
