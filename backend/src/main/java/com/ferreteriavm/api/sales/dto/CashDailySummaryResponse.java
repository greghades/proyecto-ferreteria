package com.ferreteriavm.api.sales.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CashDailySummaryResponse(
        LocalDate date,
        int confirmedSalesCount,
        int cancelledSalesCount,
        BigDecimal totalSalesUsd,
        BigDecimal totalSalesVes,
        BigDecimal totalCollectedUsd,
        BigDecimal totalCollectedVes,
        BigDecimal totalCollectedReferenceUsd,
        int collectionsCount,
        BigDecimal collectionsCollectedUsd,
        BigDecimal collectionsCollectedVes,
        List<PaymentMethodSummaryResponse> byPaymentMethod) {}
