package com.ferreteriavm.api.sales.dto;

import java.math.BigDecimal;

public record PaymentMethodSummaryResponse(
        Long paymentMethodId,
        String paymentMethodName,
        String currency,
        int paymentCount,
        BigDecimal totalOriginalAmount,
        BigDecimal totalReferenceUsd) {}
