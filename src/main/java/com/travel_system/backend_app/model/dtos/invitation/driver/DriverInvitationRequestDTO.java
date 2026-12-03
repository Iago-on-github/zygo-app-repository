package com.travel_system.backend_app.model.dtos.invitation.driver;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DriverInvitationRequestDTO(
        @Email
        @NotBlank
        String email,

        @NotNull
        @Valid
        DriverInvitationDTO driverInvitation
) {
}
