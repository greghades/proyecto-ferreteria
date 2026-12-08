package com.ferreteriavm.api.inventory.dto;

import java.math.BigDecimal;

public record LowStockAlertResponse(
        Long productId,
        String productCode,
        String productName,
        String categoryName,
        String baseUnitAbbreviation,
        BigDecimal currentStock,
        BigDecimal minimumStock,
        boolean outOfStock
) {}
