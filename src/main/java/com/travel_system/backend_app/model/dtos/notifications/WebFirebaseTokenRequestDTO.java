package com.travel_system.backend_app.model.dtos.notifications;

import com.travel_system.backend_app.model.enums.Platform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record WebFirebaseTokenRequestDTO(@NotBlank String token, @NotNull Platform platform) {
}
