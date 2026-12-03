package com.travel_system.backend_app.model.dtos.request;

import com.travel_system.backend_app.model.enums.GeneralStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateStatusDTO(@NotNull GeneralStatus status) {
}
