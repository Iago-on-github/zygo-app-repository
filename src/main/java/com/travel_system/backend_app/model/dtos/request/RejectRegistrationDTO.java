package com.travel_system.backend_app.model.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectRegistrationDTO(

        @NotBlank
        @Size(max = 500, message = "O motivo da rejeição deve ter até 500 caracteres")
        String rejectionReason
) {
}
