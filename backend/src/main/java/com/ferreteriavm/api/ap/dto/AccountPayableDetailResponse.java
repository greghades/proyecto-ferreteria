package com.ferreteriavm.api.ap.dto;

import com.ferreteriavm.api.ap.AccountPayable;
import com.ferreteriavm.api.ap.AccountPayableStatus;
import com.ferreteriavm.api.ap.SupplierPayment;
import com.ferreteriavm.api.purchase.dto.PurchaseItemResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record AccountPayableDetailResponse(
        Long id,
        Long purchaseId,
        String purchaseNumber,
        String supplierReference,
        LocalDate purchaseDate,
        Long supplierId,
        String supplierName,
        String supplierDocumentId,
        String supplierPhone,
        String currency,
        BigDecimal originalAmount,
        BigDecimal outstandingAmount,
        BigDecimal originalAmountUsd,
        BigDecimal outstandingAmountUsd,
        LocalDate dueDate,
        boolean overdue,
        boolean dueSoon,
        AccountPayableStatus status,
        Instant createdAt,
        List<PurchaseItemResponse> items,
        List<SupplierPaymentResponse> payments) {

    public static AccountPayableDetailResponse from(
            AccountPayable ap, List<SupplierPayment> payments, LocalDate today) {
        boolean isOpen =
                ap.getStatus() == AccountPayableStatus.UNPAID
                        || ap.getStatus() == AccountPayableStatus.PARTIALLY_PAID;
        boolean overdue = isOpen && ap.getDueDate() != null && ap.getDueDate().isBefore(today);
        boolean dueSoon = isOpen
                && ap.getDueDate() != null
                && !ap.getDueDate().isBefore(today)
                && !ap.getDueDate().isAfter(today.plusDays(7));

        return new AccountPayableDetailResponse(
                ap.getId(),
                ap.getPurchase().getId(),
                ap.getPurchase().getPurchaseNumber(),
                ap.getPurchase().getSupplierReference(),
                ap.getPurchase().getPurchaseDate(),
                ap.getSupplier().getId(),
                ap.getSupplier().getName(),
                ap.getSupplier().getDocumentId(),
                ap.getSupplier().getPhone(),
                ap.getCurrency(),
                ap.getOriginalAmount(),
                ap.getOutstandingAmount(),
                ap.getOriginalAmountUsd(),
                ap.getOutstandingAmountUsd(),
                ap.getDueDate(),
                overdue,
                dueSoon,
                ap.getStatus(),
                ap.getCreatedAt(),
                ap.getPurchase().getItems().stream().map(PurchaseItemResponse::from).toList(),
                payments.stream().map(SupplierPaymentResponse::from).toList());
    }
}
