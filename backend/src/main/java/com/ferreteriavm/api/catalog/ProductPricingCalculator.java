package com.ferreteriavm.api.catalog;

import com.ferreteriavm.api.common.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

@Component
public class ProductPricingCalculator {

    public static final BigDecimal DEFAULT_MARKUP_PCT = new BigDecimal("40.0000");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public record PricingResult(
            BigDecimal costBaseUsd,
            BigDecimal markupPct,
            BigDecimal salePrice,
            BigDecimal offerPriceUsd,
            BigDecimal minimumStock) {}

    public PricingResult calculate(
            BigDecimal rawCostUsd,
            BigDecimal rawMarkupPct,
            BigDecimal rawSalePrice,
            BigDecimal rawOfferPriceUsd,
            BigDecimal rawMinimumStock) {
        BigDecimal cost = rawCostUsd != null
                ? rawCostUsd.setScale(6, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        BigDecimal markupPct = rawMarkupPct != null
                ? rawMarkupPct.setScale(4, RoundingMode.HALF_UP)
                : DEFAULT_MARKUP_PCT;

        BigDecimal salePrice;
        if (rawSalePrice != null) {
            salePrice = rawSalePrice.setScale(4, RoundingMode.HALF_UP);
        } else if (cost.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal factor = BigDecimal.ONE.add(markupPct.divide(HUNDRED, 8, RoundingMode.HALF_UP));
            salePrice = cost.multiply(factor).setScale(4, RoundingMode.HALF_UP);
        } else {
            salePrice = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }

        BigDecimal offerPriceUsd = rawOfferPriceUsd != null
                ? rawOfferPriceUsd.setScale(4, RoundingMode.HALF_UP)
                : null;
        if (offerPriceUsd != null
                && salePrice.compareTo(BigDecimal.ZERO) > 0
                && offerPriceUsd.compareTo(salePrice) >= 0) {
            throw new BusinessException("El precio de oferta en divisas debe ser menor al precio de venta regular");
        }
        BigDecimal minimumStock = rawMinimumStock != null
                ? rawMinimumStock.setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        return new PricingResult(cost, markupPct, salePrice, offerPriceUsd, minimumStock);
    }

    public BigDecimal calculateEffectiveMarkupPct(BigDecimal cost, BigDecimal salePrice) {
        if (cost == null || salePrice == null) {
            return null;
        }
        if (cost.compareTo(BigDecimal.ZERO) <= 0 || salePrice.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return salePrice
                .subtract(cost)
                .divide(cost, 8, RoundingMode.HALF_UP)
                .multiply(HUNDRED)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public boolean isPricePending(BigDecimal salePrice) {
        return salePrice == null || salePrice.compareTo(BigDecimal.ZERO) == 0;
    }

    public BigDecimal toVes(BigDecimal usdAmount, BigDecimal rateVesPerUsd) {
        if (usdAmount == null || rateVesPerUsd == null) {
            return null;
        }
        return usdAmount.multiply(rateVesPerUsd).setScale(4, RoundingMode.HALF_UP);
    }
}
