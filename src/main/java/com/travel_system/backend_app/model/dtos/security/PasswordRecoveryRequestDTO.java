package com.travel_system.backend_app.model.dtos.security;

// informações que o user envia para realizar a recuperação da senha

import com.travel_system.backend_app.model.enums.Channel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PasswordRecoveryRequestDTO(@NotBlank @Size(max = 254) String identifier, @NotNull Channel channel) {
}
