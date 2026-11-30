package com.travel_system.backend_app.projections;

import com.travel_system.backend_app.model.enums.MinorResponsibleWarningStage;

import java.time.LocalDate;
import java.util.UUID;

public interface StudentResponsibleRequirementView {
    UUID getStudentId();
    UUID getUserAccountId();
    UUID getCustomerId();
    LocalDate getBirthdate();
    LocalDate getWithoutResponsibleSince();
    MinorResponsibleWarningStage getMinorResponsibleWarningStage();
    LocalDate getMinorResponsibleWarnedLimitDate();

    LocalDate getRequireResponsibleForMinorSince();
}