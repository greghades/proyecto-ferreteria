package com.ferreteriavm.api.purchase.dto;

import com.ferreteriavm.api.purchase.PurchaseItem;
import java.math.BigDecimal;

public record PurchaseItemResponse(
        Long id,
        Long productId,
        String productCode,
        String productName,
        Long productUnitId,
        String unitName,
        String unitAbbreviation,
        BigDecimal quantityEntered,
        BigDecimal conversionFactorSnapshot,
        BigDecimal quantityBase,
        BigDecimal unitCost,
        BigDecimal unitCostBaseUsd,
        BigDecimal lineTotal) {

    public static PurchaseItemResponse from(PurchaseItem item) {
        String unitName = item.getProductUnit() != null
                ? item.getProductUnit().getUnit().getName()
                : item.getProduct().getBaseUnit().getName();
        String unitAbbr = item.getProductUnit() != null
                ? item.getProductUnit().getUnit().getAbbreviation()
                : item.getProduct().getBaseUnit().getAbbreviation();
        return new PurchaseItemResponse(
                item.getId(),
                item.getProduct().getId(),
                item.getProduct().getCode(),
                item.getProduct().getName(),
                item.getProductUnit() != null ? item.getProductUnit().getId() : null,
                unitName,
                unitAbbr,
                item.getQuantityEntered(),
                item.getConversionFactorSnapshot(),
                item.getQuantityBase(),
                item.getUnitCost(),
                item.getUnitCostBaseUsd(),
                item.getLineTotal());
    }
}
