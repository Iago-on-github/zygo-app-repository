package com.travel_system.backend_app.model.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentRejectDTO(@NotBlank @Size(max = 500) String rejectReason) {
}
