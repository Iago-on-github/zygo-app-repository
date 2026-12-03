package com.travel_system.backend_app.model.dtos.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordRecoveryResetDTO(
        @NotBlank
        String resetToken,

        @NotBlank
        @Size(min = 7, max = 75, message = "A sua nova senha deve ter entre 7 e 75 caracteres")
        String newPassword,
        @NotBlank
        @Size(min = 7, max = 75, message = "A sua nova senha deve ter entre 7 e 75 caracteres")
        String confirmPassword) {
}
