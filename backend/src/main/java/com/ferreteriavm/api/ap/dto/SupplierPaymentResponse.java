package com.ferreteriavm.api.ap.dto;

import com.ferreteriavm.api.ap.SupplierPayment;
import java.math.BigDecimal;
import java.time.Instant;

public record SupplierPaymentResponse(
        Long id,
        Long paymentMethodId,
        String paymentMethodName,
        String currency,
        BigDecimal amount,
        BigDecimal exchangeRateValue,
        BigDecimal amountReferenceUsd,
        Instant paidAt,
        String reference,
        String recordedByUsername,
        String recordedByFullName) {

    public static SupplierPaymentResponse from(SupplierPayment payment) {
        return new SupplierPaymentResponse(
                payment.getId(),
                payment.getPaymentMethod().getId(),
                payment.getPaymentMethod().getName(),
                payment.getCurrency(),
                payment.getAmount(),
                payment.getExchangeRateValue(),
                payment.getAmountReferenceUsd(),
                payment.getPaidAt(),
                payment.getReference(),
                payment.getUser().getUsername(),
                payment.getUser().getFullName());
    }
}
