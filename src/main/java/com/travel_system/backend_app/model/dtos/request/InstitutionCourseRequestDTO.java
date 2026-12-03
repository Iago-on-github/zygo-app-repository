package com.travel_system.backend_app.model.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InstitutionCourseRequestDTO(
        @NotBlank
        @Size(max = 50, message = "O nome do seu curso deve ter ao máximo 50 caracteres")
        String courseName
) {
}
