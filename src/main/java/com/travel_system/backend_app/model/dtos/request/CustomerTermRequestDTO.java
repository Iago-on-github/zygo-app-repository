package com.travel_system.backend_app.model.dtos.request;

import com.fasterxml.jackson.annotation.JsonFormat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CustomerTermRequestDTO(
        @NotBlank
        @Size(min = 4, max = 50, message = "O nome precisa ter entre 4 e 50 caracteres")
        String name,

        @NotNull
        @JsonFormat(pattern = "dd/MM/yyyy")
        LocalDate startTerm,

        @NotNull
        @JsonFormat(pattern = "dd/MM/yyyy")
        LocalDate endTerm
) {
}
