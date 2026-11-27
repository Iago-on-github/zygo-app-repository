package com.travel_system.backend_app.projections;

import com.travel_system.backend_app.model.enums.InactivityStage;
import com.travel_system.backend_app.model.enums.UserAccountType;

import java.time.Instant;
import java.util.UUID;

public interface UserAccountInactivityView {
    UUID getUserAccountId();
    UserAccountType getUserAccountType();
    UUID getCustomerId();
    UUID getOwnerId();
    InactivityStage getInactivityStage();
    Instant getLastActivityAt();
    Instant getInactiveAt();
    Instant getInactivityStageAt();
}
