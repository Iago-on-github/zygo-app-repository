package com.travel_system.backend_app.model.dtos.invitation.admin;

import com.travel_system.backend_app.interfaces.InvitationProfileData;
import com.travel_system.backend_app.model.enums.TargetUserType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdministratorInvitationDTO(
        @NotBlank(message = "O seu cargo de responsável é obrigatório")
        @Size(min = 4, max = 20, message = "O seu cargo de responsável deve ter entre 4 e 20 caracteres")
        String jobTitle

) implements InvitationProfileData {
    @Override
    public TargetUserType targetUserType() {
        return TargetUserType.ADMINISTRATOR;
    }
}
