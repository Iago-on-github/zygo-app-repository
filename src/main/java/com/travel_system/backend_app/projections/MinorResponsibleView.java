package com.travel_system.backend_app.projections;

import java.time.LocalDate;
import java.util.UUID;

public interface MinorResponsibleView {
    String getStudentName();
    LocalDate getBirthdate();
    UUID getCustomerId();
    String getResponsibleEmail();
}
