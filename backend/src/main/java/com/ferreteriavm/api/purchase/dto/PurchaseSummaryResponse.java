package com.ferreteriavm.api.purchase.dto;

import com.ferreteriavm.api.purchase.Purchase;
import com.ferreteriavm.api.purchase.PurchaseCurrency;
import com.ferreteriavm.api.purchase.PurchaseStatus;
import com.ferreteriavm.api.sales.PaymentCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record PurchaseSummaryResponse(
        Long id,
        String purchaseNumber,
        LocalDate purchaseDate,
        Instant registeredAt,
        Long supplierId,
        String supplierName,
        String supplierReference,
        PurchaseCurrency currency,
        BigDecimal exchangeRateValue,
        BigDecimal totalOriginalAmount,
        BigDecimal totalAmountUsd,
        PaymentCondition paymentCondition,
        PurchaseStatus purchaseStatus,
        boolean updateCatalogCost,
        LocalDate dueDate,
        int itemsCount,
        Instant confirmedAt,
        Instant cancelledAt,
        String cancellationReason) {

    public static PurchaseSummaryResponse from(Purchase p) {
        return new PurchaseSummaryResponse(
                p.getId(),
                p.getPurchaseNumber(),
                p.getPurchaseDate(),
                p.getRegisteredAt(),
                p.getSupplier().getId(),
                p.getSupplier().getName(),
                p.getSupplierReference(),
                p.getCurrency(),
                p.getExchangeRateValue(),
                p.getTotalOriginalAmount(),
                p.getTotalAmountUsd(),
                p.getPaymentCondition(),
                p.getPurchaseStatus(),
                p.isUpdateCatalogCost(),
                p.getDueDate(),
                p.getItems().size(),
                p.getConfirmedAt(),
                p.getCancelledAt(),
                p.getCancellationReason());
    }
}
