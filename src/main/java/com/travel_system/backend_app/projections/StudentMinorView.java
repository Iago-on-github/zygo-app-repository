package com.travel_system.backend_app.projections;

import java.time.LocalDate;

public interface StudentMinorView {
    LocalDate getBirthDate();
    LocalDate getWithoutResponsibleSince();
    Boolean getHasResponsible();
}
