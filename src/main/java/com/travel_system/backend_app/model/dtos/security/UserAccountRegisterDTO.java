package com.travel_system.backend_app.model.dtos.security;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserAccountRegisterDTO(
        @NotBlank(message = "O email é obrigatório")
        @Email
        String email,

        @NotBlank
        @Size(min = 7, max = 75, message = "A senha deve ter entre 7 e 75 caracteres")
        String password,

        @AssertTrue
        boolean acceptedTerms

) {
}
