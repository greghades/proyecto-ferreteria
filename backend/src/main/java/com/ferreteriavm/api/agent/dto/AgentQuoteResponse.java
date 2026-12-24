package com.ferreteriavm.api.agent.dto;

import java.math.BigDecimal;
import java.util.List;

public record AgentQuoteResponse(
        BigDecimal rate,
        List<QuotedItem> items,
        BigDecimal totalUsd,
        BigDecimal totalVes,
        BigDecimal totalOfferUsd) {

    public record QuotedItem(
            Long productId,
            String code,
            String name,
            String unitName,
            BigDecimal quantity,
            BigDecimal unitPriceUsd,
            BigDecimal unitPriceVes,
            BigDecimal offerUnitPriceUsd,
            BigDecimal subtotalUsd,
            BigDecimal subtotalVes,
            BigDecimal subtotalOfferUsd,
            BigDecimal availableStock,
            boolean sufficientStock) {}
}
