package com.travel_system.backend_app.model.dtos.security;

import com.travel_system.backend_app.model.enums.SensitiveOperationType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SetupAuthProcessDTO(@NotBlank String password, @NotNull SensitiveOperationType type) {
}
