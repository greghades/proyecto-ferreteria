package com.ferreteriavm.api.purchase.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CreatePurchaseItemRequest(
        @NotNull(message = "El producto es obligatorio") Long productId,
        Long productUnitId,
        @NotNull(message = "La cantidad es obligatoria")
                @DecimalMin(value = "0.0001", message = "La cantidad debe ser mayor a cero")
                BigDecimal quantity,
        @NotNull(message = "El costo unitario es obligatorio")
                @DecimalMin(value = "0.0001", message = "El costo unitario debe ser mayor a cero")
                BigDecimal unitCost) {}
