package com.travel_system.backend_app.projections;

import java.time.LocalDate;

public interface CustomerMinorRequirementView {
    Boolean getRequired();
    LocalDate getRequiredSince();
}
