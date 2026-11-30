package com.travel_system.backend_app.events;

import com.travel_system.backend_app.model.enums.MinorResponsibleWarningStage;

import java.time.LocalDate;
import java.util.UUID;

// evento para lembretes aos alunos menores para avisa-los sobre a exigência de um responsável a eles

public record MinorResponsibleWarningEvent(
        UUID studentId,
        UUID userAccountId,
        MinorResponsibleWarningStage minorResponsibleWarningStage,
        LocalDate minorResponsibleWarnedLimitDate
) {
}
