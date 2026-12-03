package com.travel_system.backend_app.model.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

public record StudentInstitutionRequestDTO(
        @NotNull
        UUID institutionId,

        @NotEmpty
        Set<UUID> courseIds,

        @NotBlank
        @Size(max = 100, message = "O número da sua matrícula deve ter até 100 caracteres")
        String poolOfEnrollment
) {
}
