package com.ferreteriavm.api.ar.dto;

import com.ferreteriavm.api.ar.AccountReceivable;
import com.ferreteriavm.api.ar.AccountReceivableStatus;
import com.ferreteriavm.api.ar.CustomerPayment;
import com.ferreteriavm.api.sales.dto.SaleItemResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record AccountReceivableDetailResponse(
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
        Instant createdAt,
        List<SaleItemResponse> items,
        List<CustomerPaymentResponse> payments) {

    public static AccountReceivableDetailResponse from(
            AccountReceivable ar,
            List<CustomerPayment> payments,
            boolean includeCost,
            LocalDate today) {
        boolean isOpen =
                ar.getStatus() == AccountReceivableStatus.UNPAID
                        || ar.getStatus() == AccountReceivableStatus.PARTIALLY_PAID;
        boolean overdue = isOpen && ar.getDueDate() != null && ar.getDueDate().isBefore(today);

        return new AccountReceivableDetailResponse(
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
                ar.getCreatedAt(),
                ar.getSale().getItems().stream()
                        .map(item -> SaleItemResponse.from(item, ar.getSale().getCurrency(), includeCost))
                        .toList(),
                payments.stream().map(CustomerPaymentResponse::from).toList());
    }
}
