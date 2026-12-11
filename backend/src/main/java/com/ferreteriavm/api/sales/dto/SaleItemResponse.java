package com.ferreteriavm.api.sales.dto;

import com.ferreteriavm.api.sales.SaleCurrency;
import com.ferreteriavm.api.sales.SaleItem;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record SaleItemResponse(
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
        BigDecimal catalogUnitPrice,
        BigDecimal negotiatedUnitPrice,
        BigDecimal effectiveUnitPrice,
        boolean offerApplied,
        String authorizedByUsername,
        BigDecimal historicalUnitCostBaseUsd,
        BigDecimal effectiveMarkupPct,
        BigDecimal lineTotal) {

    public static SaleItemResponse from(SaleItem item, SaleCurrency saleCurrency, boolean includeCost) {
        BigDecimal effectiveUnitPrice = item.getNegotiatedUnitPrice() != null
                ? item.getNegotiatedUnitPrice()
                : item.getCatalogUnitPrice();

        String unitName = item.getProductUnit() != null
                ? item.getProductUnit().getUnit().getName()
                : item.getProduct().getBaseUnit().getName();
        String unitAbbreviation = item.getProductUnit() != null
                ? item.getProductUnit().getUnit().getAbbreviation()
                : item.getProduct().getBaseUnit().getAbbreviation();

        boolean offerApplied = false;
        if (saleCurrency == SaleCurrency.USD
                && item.getNegotiatedUnitPrice() == null
                && item.getProduct().getOfferPriceUsd() != null) {
            BigDecimal expectedOfferCatalogPrice = item.getProduct()
                    .getOfferPriceUsd()
                    .multiply(item.getConversionFactorSnapshot())
                    .setScale(4, RoundingMode.HALF_UP);
            offerApplied = item.getCatalogUnitPrice().compareTo(expectedOfferCatalogPrice) == 0;
        }

        return new SaleItemResponse(
                item.getId(),
                item.getProduct().getId(),
                item.getProduct().getCode(),
                item.getProduct().getName(),
                item.getProductUnit() != null ? item.getProductUnit().getId() : null,
                unitName,
                unitAbbreviation,
                item.getQuantityEntered(),
                item.getConversionFactorSnapshot(),
                item.getQuantityBase(),
                item.getCatalogUnitPrice(),
                item.getNegotiatedUnitPrice(),
                effectiveUnitPrice,
                offerApplied,
                item.getAuthorizedByUser() != null ? item.getAuthorizedByUser().getUsername() : null,
                includeCost ? item.getHistoricalUnitCostBaseUsd() : null,
                includeCost ? item.getEffectiveMarkupPct() : null,
                item.getLineTotal());
    }
}
