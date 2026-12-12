package com.ferreteriavm.api.sales.dto;

import com.ferreteriavm.api.sales.PaymentCondition;
import com.ferreteriavm.api.sales.Sale;
import com.ferreteriavm.api.sales.SaleCurrency;
import com.ferreteriavm.api.sales.SalePayment;
import com.ferreteriavm.api.sales.SaleStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record SaleDetailResponse(
        Long id,
        String receiptNumber,
        LocalDate saleDate,
        Instant registeredAt,
        SaleCurrency currency,
        BigDecimal exchangeRateValue,
        BigDecimal totalOriginalAmount,
        BigDecimal totalAmountUsd,
        BigDecimal totalVes,
        BigDecimal paidUsd,
        BigDecimal changeUsd,
        BigDecimal changeVes,
        PaymentCondition paymentCondition,
        SaleStatus saleStatus,
        Long customerId,
        String customerName,
        LocalDate dueDate,
        String createdByUsername,
        String createdByFullName,
        Instant cancelledAt,
        String cancellationReason,
        List<SaleItemResponse> items,
        List<SalePaymentResponse> payments) {

    public static SaleDetailResponse from(Sale sale, boolean includeCost) {
        return from(sale, includeCost, null, null);
    }

    public static SaleDetailResponse from(
            Sale sale, boolean includeCost, String customerName, LocalDate dueDate) {
        BigDecimal totalVes = sale.getTotalAmountUsd()
                .multiply(sale.getExchangeRateValue())
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal paidUsd = sale.getPayments().stream()
                .map(SalePayment::getAmountReferenceUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal diff = paidUsd.subtract(sale.getTotalAmountUsd()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal changeUsd = diff.compareTo(BigDecimal.ZERO) > 0
                ? diff
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal changeVes = changeUsd
                .multiply(sale.getExchangeRateValue())
                .setScale(4, RoundingMode.HALF_UP);

        return new SaleDetailResponse(
                sale.getId(),
                sale.getReceiptNumber(),
                sale.getSaleDate(),
                sale.getRegisteredAt(),
                sale.getCurrency(),
                sale.getExchangeRateValue(),
                sale.getTotalOriginalAmount(),
                sale.getTotalAmountUsd(),
                totalVes,
                paidUsd,
                changeUsd,
                changeVes,
                sale.getPaymentCondition(),
                sale.getSaleStatus(),
                sale.getCustomerId(),
                customerName,
                dueDate,
                sale.getCreatedByUser().getUsername(),
                sale.getCreatedByUser().getFullName(),
                sale.getCancelledAt(),
                sale.getCancellationReason(),
                sale.getItems().stream()
                        .map(item -> SaleItemResponse.from(item, sale.getCurrency(), includeCost))
                        .toList(),
                sale.getPayments().stream().map(SalePaymentResponse::from).toList());
    }
}
