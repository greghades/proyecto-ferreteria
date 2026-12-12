package com.ferreteriavm.api.ar.dto;

import com.ferreteriavm.api.ar.AccountReceivable;
import com.ferreteriavm.api.ar.AccountReceivableStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record AccountReceivableSummaryResponse(
        Long id,
        Long saleId,
        String receiptNumber,
        LocalDate saleDate,
        Long customerId,
        String customerName,
        String customerDocumentId,
        String customerPhone,
        String currency,
        BigDecimal originalAmount,
        BigDecimal outstandingAmount,
        BigDecimal originalAmountUsd,
        BigDecimal outstandingAmountUsd,
        LocalDate dueDate,
        boolean overdue,
        AccountReceivableStatus status,
        Instant createdAt) {

    public static AccountReceivableSummaryResponse from(AccountReceivable ar, LocalDate today) {
        boolean isOpen =
                ar.getStatus() == AccountReceivableStatus.UNPAID
                        || ar.getStatus() == AccountReceivableStatus.PARTIALLY_PAID;
        boolean overdue = isOpen && ar.getDueDate() != null && ar.getDueDate().isBefore(today);

        return new AccountReceivableSummaryResponse(
                ar.getId(),
                ar.getSale().getId(),
                ar.getSale().getReceiptNumber(),
                ar.getSale().getSaleDate(),
                ar.getCustomer().getId(),
                ar.getCustomer().getName(),
                ar.getCustomer().getDocumentId(),
                ar.getCustomer().getPhone(),
                ar.getCurrency(),
                ar.getOriginalAmount(),
                ar.getOutstandingAmount(),
                ar.getOriginalAmountUsd(),
                ar.getOutstandingAmountUsd(),
                ar.getDueDate(),
                overdue,
                ar.getStatus(),
                ar.getCreatedAt());
    }
}
