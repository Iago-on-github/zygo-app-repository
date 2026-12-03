package com.travel_system.backend_app.model.dtos.invitation.student;

import com.travel_system.backend_app.interfaces.InvitationProfileData;
import com.travel_system.backend_app.model.enums.InstitutionType;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.enums.TargetUserType;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record StudentInvitationDTO(
        @NotEmpty
        Set<Shift> studentShifts
) implements InvitationProfileData {

        @Override
        public TargetUserType targetUserType() {
           return TargetUserType.STUDENT;
        }
}

// dados operacionais do estudante ao entrar no customer p/ usar com o profileData
