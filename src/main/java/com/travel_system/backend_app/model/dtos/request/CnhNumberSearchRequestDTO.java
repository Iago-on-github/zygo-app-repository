package com.travel_system.backend_app.model.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CnhNumberSearchRequestDTO(
        @NotBlank
        @Pattern(regexp = "\\d{11}|\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}", message = "CNH number inválido")
        String cnhNumber
) {
}
