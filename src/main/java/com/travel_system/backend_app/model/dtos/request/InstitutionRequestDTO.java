package com.travel_system.backend_app.model.dtos.request;

import com.travel_system.backend_app.model.enums.InstitutionType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record InstitutionRequestDTO(
        @NotBlank
        @Size(min = 4, max = 50, message = "O nome da instituição deve ter entre 4 e 50 caracteres")
        String institutionName,

        @NotNull
        InstitutionType institutionType,

        @NotEmpty
        Set<@NotBlank @Size(min = 4, max = 50, message = "Cada curso deve ter entre 4 e 50 caracteres") String> courses
) {
}
