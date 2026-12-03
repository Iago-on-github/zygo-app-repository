package com.travel_system.backend_app.model.dtos.route;

import com.travel_system.backend_app.model.enums.TravelDirection;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record AssociateRouteStopToStandardRouteDTO(
        @NotNull
        @Positive(message = "O valor deve ser maior que zero.")
        int sequence,
        @NotNull
        boolean isOptionalSpot,
        @NotNull
        TravelDirection travelDirection
) {
}
