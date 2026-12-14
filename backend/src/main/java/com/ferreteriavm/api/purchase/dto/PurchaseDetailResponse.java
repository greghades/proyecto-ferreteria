package com.ferreteriavm.api.purchase.dto;

import com.ferreteriavm.api.purchase.Purchase;
import com.ferreteriavm.api.purchase.PurchaseCurrency;
import com.ferreteriavm.api.purchase.PurchaseStatus;
import com.ferreteriavm.api.sales.PaymentCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseDetailResponse(
        Long id,
        String purchaseNumber,
        LocalDate purchaseDate,
        Instant registeredAt,
        Long supplierId,
        String supplierName,
        String supplierDocumentId,
        String supplierReference,
        PurchaseCurrency currency,
        BigDecimal exchangeRateValue,
        String exchangeRateSource,
        BigDecimal totalOriginalAmount,
        BigDecimal totalAmountUsd,
        PaymentCondition paymentCondition,
        PurchaseStatus purchaseStatus,
        boolean updateCatalogCost,
        LocalDate dueDate,
        String createdByFullName,
        String confirmedByFullName,
        Instant confirmedAt,
        Instant cancelledAt,
        String cancellationReason,
        String notes,
        List<PurchaseItemResponse> items) {

    public static PurchaseDetailResponse from(Purchase p) {
        return new PurchaseDetailResponse(
                p.getId(),
                p.getPurchaseNumber(),
                p.getPurchaseDate(),
                p.getRegisteredAt(),
                p.getSupplier().getId(),
                p.getSupplier().getName(),
                p.getSupplier().getDocumentId(),
                p.getSupplierReference(),
                p.getCurrency(),
                p.getExchangeRateValue(),
                p.getExchangeRateSource(),
                p.getTotalOriginalAmount(),
                p.getTotalAmountUsd(),
                p.getPaymentCondition(),
                p.getPurchaseStatus(),
                p.isUpdateCatalogCost(),
                p.getDueDate(),
                p.getCreatedByUser().getFullName(),
                p.getConfirmedByUser() != null ? p.getConfirmedByUser().getFullName() : null,
                p.getConfirmedAt(),
                p.getCancelledAt(),
                p.getCancellationReason(),
                p.getNotes(),
                p.getItems().stream().map(PurchaseItemResponse::from).toList());
    }
}
