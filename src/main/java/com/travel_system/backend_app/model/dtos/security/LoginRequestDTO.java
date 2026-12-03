package com.travel_system.backend_app.model.dtos.security;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequestDTO(
        @Email(message = "insira um email válido")
        @NotBlank(message = "email obrigatório")
        String email,
        @NotBlank(message = "senha obrigatória")
        String password) {
}
