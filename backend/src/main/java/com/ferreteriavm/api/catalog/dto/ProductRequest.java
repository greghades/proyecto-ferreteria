package com.ferreteriavm.api.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProductRequest(
        @NotNull(message = "La categoría es obligatoria")
        Long categoryId,
        @NotNull(message = "La unidad base es obligatoria")
        Long baseUnitId,
        @Size(max = 64, message = "El código no puede superar 64 caracteres")
        String code,
        @NotBlank(message = "El nombre del producto es obligatorio")
        @Size(max = 200, message = "El nombre no puede superar 200 caracteres")
        String name,
        @DecimalMin(value = "0.000000", message = "El costo no puede ser negativo")
        BigDecimal referenceUnitCostBaseUsd,
        @DecimalMin(value = "0.0000", message = "El margen no puede ser negativo")
        BigDecimal markupPct,
        @DecimalMin(value = "0.0000", message = "El precio de venta no puede ser negativo")
        BigDecimal salePrice,
        @DecimalMin(value = "0.0001", message = "El precio de oferta debe ser mayor que cero")
        BigDecimal offerPriceUsd,
        @DecimalMin(value = "0.0000", message = "El stock mínimo no puede ser negativo")
        BigDecimal minimumStock
) {}
