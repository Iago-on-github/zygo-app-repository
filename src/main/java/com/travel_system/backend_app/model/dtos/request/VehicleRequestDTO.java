package com.travel_system.backend_app.model.dtos.request;

import com.travel_system.backend_app.model.enums.VehicleType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VehicleRequestDTO(
        @NotBlank
        @Size(min = 3, max = 25, message = "O numero do veículo deve ter entre 3 e 25 caracteres")
        String vehicleNumber,

        @NotNull
        VehicleType vehicleType,

        @NotBlank
        @Size(max = 25, message = "A cor do veículo pode ter no máximo 25 caracteres")
        String color,

        @NotBlank
        @Size(min = 7, max = 7, message = "A placa do veículo deve ter 7 caracteres")
        String numberPlate
) {
}
