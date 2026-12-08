package com.ferreteriavm.api.inventory.dto;

import com.ferreteriavm.api.inventory.MovementType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ManualMovementRequest(
        @NotNull(message = "El producto es obligatorio") Long productId,
        @NotNull(message = "El tipo de movimiento es obligatorio") MovementType movementType,
        Long productUnitId,
        @NotNull(message = "La cantidad es obligatoria") BigDecimal quantity,
        @NotBlank(message = "El motivo es obligatorio") String reason,
        String note
) {}
