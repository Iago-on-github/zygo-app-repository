package com.travel_system.backend_app.model.dtos.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.travel_system.backend_app.model.enums.CnhCategory;
import jakarta.validation.constraints.*;
import org.springframework.cglib.core.Local;

import java.time.LocalDate;
import java.util.Set;

public record CnhRequestDTO(
        @NotBlank
        @Size(min = 11, max = 11, message = "A numeração da sua CNH deve conter no maximo 11 digitos")
        String cnhNumber,

        @NotNull @NotEmpty
        Set<CnhCategory> cnhCategories,

        @NotNull
        @Future(message = "A data de expiração da sua carteira deve estar no futuro")
        @JsonFormat(pattern = "dd/MM/yyyy")
        LocalDate cnhExpirationDate,

        @NotNull
        @Past(message = "A data da primeira emissão deve estar no passado")
        @JsonFormat(pattern = "dd/MM/yyyy")
        LocalDate cnhFirstIssueDate
) {
}
