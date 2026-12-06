package com.ferreteriavm.api.catalog.dto;

import com.ferreteriavm.api.catalog.ProductUnit;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record ProductUnitResponse(
        Long id,
        Long unitId,
        String unitName,
        String unitAbbreviation,
        BigDecimal conversionFactorToBase,
        boolean canPurchase,
        boolean canSell,
        boolean allowsFraction
) {
    public static ProductUnitResponse from(ProductUnit pu) {
        return new ProductUnitResponse(
                pu.getId(),
                pu.getUnit().getId(),
                pu.getUnit().getName(),
                pu.getUnit().getAbbreviation(),
                pu.getConversionFactorToBase().setScale(4, RoundingMode.HALF_UP),
                pu.isCanPurchase(),
                pu.isCanSell(),
                pu.isAllowsFraction());
    }
}
