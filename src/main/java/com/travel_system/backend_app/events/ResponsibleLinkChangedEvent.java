package com.travel_system.backend_app.events;

import com.travel_system.backend_app.model.enums.OwnerType;

import java.util.UUID;

/*
* usado para limpar o cache remanescente do summary para os alunos que fazem operações de vínculo do responsável (remove ou add)
* */

public record ResponsibleLinkChangedEvent(UUID studentId, UUID customerId) implements OwnerCacheInvalidationEvent {
    @Override
    public OwnerType ownerType() {
        return OwnerType.STUDENT;
    }

    @Override
    public UUID ownerId() {
        return studentId;
    }
}
