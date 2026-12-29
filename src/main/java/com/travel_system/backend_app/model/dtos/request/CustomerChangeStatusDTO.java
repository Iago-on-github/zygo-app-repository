package com.travel_system.backend_app.model.dtos.request;

import com.travel_system.backend_app.interfaces.SensitiveOperationData;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

import static com.travel_system.backend_app.model.enums.SensitiveOperationType.CUSTOMER_DEACTIVATED;

public record CustomerChangeStatusDTO(
        @NotBlank
        String cnpj,

        @NotNull
        GeneralStatus status
)
        implements SensitiveOperationData {
    @Override
    public SensitiveOperationType sensitiveType() {
        if (status == GeneralStatus.INACTIVE) {
            return SensitiveOperationType.CUSTOMER_DEACTIVATED;
        }

        return SensitiveOperationType.CUSTOMER_ACTIVATE;
    }
}
