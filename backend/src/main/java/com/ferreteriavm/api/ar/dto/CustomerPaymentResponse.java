package com.ferreteriavm.api.ar.dto;

import com.ferreteriavm.api.ar.CustomerPayment;
import java.math.BigDecimal;
import java.time.Instant;

public record CustomerPaymentResponse(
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

    public static CustomerPaymentResponse from(CustomerPayment payment) {
        return new CustomerPaymentResponse(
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
