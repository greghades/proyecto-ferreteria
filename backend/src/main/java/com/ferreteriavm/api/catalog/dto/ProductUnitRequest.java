package com.ferreteriavm.api.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ProductUnitRequest(
        @NotNull(message = "La unidad es obligatoria")
        Long unitId,
        @NotNull(message = "El factor de conversión es obligatorio")
        @DecimalMin(value = "0.0001", message = "El factor de conversión debe ser mayor que cero")
        BigDecimal conversionFactorToBase,
        Boolean canPurchase,
        Boolean canSell,
        Boolean allowsFraction
) {}
