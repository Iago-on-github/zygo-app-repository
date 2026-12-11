package com.travel_system.backend_app.model.dtos.request;

import com.travel_system.backend_app.model.enums.ResponsibleAdultType;
import com.travel_system.backend_app.model.enums.StudentRelationshipType;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record TransferStudentToAnotherResponsibleDTO(
        @NotNull
        UUID newResponsibleAdultId,
        @NotNull
        ResponsibleAdultType responsibleAdultType,
        @NotNull
        StudentRelationshipType relationshipType) {
}
