package com.travel_system.backend_app.model.dtos.security;

import com.travel_system.backend_app.model.enums.Channel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordRecoveryVerifyDTO(
        @NotBlank @Size(max = 256) String identifier,
        @NotNull Channel channel,
        @NotBlank @Pattern(regexp = "\\d{6}", message = "O código precisa ter 6 dígitos") String code
) {
}
