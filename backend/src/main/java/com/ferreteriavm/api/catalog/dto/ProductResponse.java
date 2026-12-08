package com.ferreteriavm.api.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductResponse(
        Long id,
        Long categoryId,
        String categoryName,
        Long baseUnitId,
        String baseUnitName,
        String baseUnitAbbreviation,
        boolean baseUnitAllowsFraction,
        String code,
        String name,
        BigDecimal referenceUnitCostBaseUsd,
        BigDecimal markupPct,
        BigDecimal effectiveMarkupPct,
        BigDecimal salePrice,
        BigDecimal salePriceVes,
        BigDecimal offerPriceUsd,
        boolean pricePending,
        BigDecimal minimumStock,
        BigDecimal currentStock,
        boolean lowStock,
        boolean active,
        Instant createdAt,
        Instant updatedAt,
        List<ProductUnitResponse> units
) {}
