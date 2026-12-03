package com.travel_system.backend_app.model.dtos.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

/*
* só a versão exibida + confirmação explícita
 * */

public record HealthConsentRequestDTO(
        @NotBlank String termVersion,
        @AssertTrue boolean accepted
) {
}
