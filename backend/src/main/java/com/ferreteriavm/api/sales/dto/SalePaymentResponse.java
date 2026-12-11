package com.ferreteriavm.api.sales.dto;

import com.ferreteriavm.api.sales.SalePayment;
import java.math.BigDecimal;
import java.time.Instant;

public record SalePaymentResponse(
        Long id,
        Long paymentMethodId,
        String paymentMethodName,
        String currency,
        BigDecimal amount,
        BigDecimal exchangeRateValue,
        BigDecimal amountReferenceUsd,
        Instant paidAt,
        String reference) {

    public static SalePaymentResponse from(SalePayment payment) {
        return new SalePaymentResponse(
                payment.getId(),
                payment.getPaymentMethod().getId(),
                payment.getPaymentMethod().getName(),
                payment.getCurrency(),
                payment.getAmount(),
                payment.getExchangeRateValue(),
                payment.getAmountReferenceUsd(),
                payment.getPaidAt(),
                payment.getReference());
    }
}
