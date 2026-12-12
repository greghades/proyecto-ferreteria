package com.ferreteriavm.api.sales.dto;

import com.ferreteriavm.api.sales.PaymentCondition;
import com.ferreteriavm.api.sales.Sale;
import com.ferreteriavm.api.sales.SaleCurrency;
import com.ferreteriavm.api.sales.SaleStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

public record SaleSummaryResponse(
        Long id,
        String receiptNumber,
        LocalDate saleDate,
        Instant registeredAt,
        SaleCurrency currency,
        BigDecimal exchangeRateValue,
        BigDecimal totalOriginalAmount,
        BigDecimal totalAmountUsd,
        BigDecimal totalVes,
        PaymentCondition paymentCondition,
        SaleStatus saleStatus,
        Long customerId,
        String customerName,
        String createdByUsername,
        String createdByFullName,
        int itemsCount,
        Instant cancelledAt,
        String cancellationReason) {

    public static SaleSummaryResponse from(Sale sale) {
        return from(sale, null);
    }

    public static SaleSummaryResponse from(Sale sale, String customerName) {
        BigDecimal totalVes = sale.getTotalAmountUsd()
                .multiply(sale.getExchangeRateValue())
                .setScale(4, RoundingMode.HALF_UP);
        return new SaleSummaryResponse(
                sale.getId(),
                sale.getReceiptNumber(),
                sale.getSaleDate(),
                sale.getRegisteredAt(),
                sale.getCurrency(),
                sale.getExchangeRateValue(),
                sale.getTotalOriginalAmount(),
                sale.getTotalAmountUsd(),
                totalVes,
                sale.getPaymentCondition(),
                sale.getSaleStatus(),
                sale.getCustomerId(),
                customerName,
                sale.getCreatedByUser().getUsername(),
                sale.getCreatedByUser().getFullName(),
                sale.getItems().size(),
                sale.getCancelledAt(),
                sale.getCancellationReason());
    }
}
