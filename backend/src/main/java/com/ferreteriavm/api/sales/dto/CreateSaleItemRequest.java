package com.ferreteriavm.api.sales.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CreateSaleItemRequest(
        @NotNull(message = "El producto es obligatorio") Long productId,
        Long productUnitId,
        @NotNull(message = "La cantidad es obligatoria")
                @DecimalMin(value = "0.0001", message = "La cantidad debe ser mayor a cero")
                BigDecimal quantity,
        @DecimalMin(value = "0.0001", message = "El precio negociado debe ser mayor a cero")
                BigDecimal negotiatedUnitPriceUsd) {}
