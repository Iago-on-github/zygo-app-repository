package com.travel_system.backend_app.model.dtos.invitation.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AdministratorInvitationRequestDTO(
        @Email
        @NotBlank
        String email,

        @NotNull
        @Valid
        AdministratorInvitationDTO admInvitation
) {
}
