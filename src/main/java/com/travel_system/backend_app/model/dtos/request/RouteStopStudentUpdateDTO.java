package com.travel_system.backend_app.model.dtos.request;

import com.travel_system.backend_app.model.enums.TravelDirection;
import com.travel_system.backend_app.model.enums.TravelPeriod;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record RouteStopStudentUpdateDTO(
        @NotNull
        UUID routeStopId,
        TravelDirection travelDirection,
        TravelPeriod travelPeriod
) {
}
