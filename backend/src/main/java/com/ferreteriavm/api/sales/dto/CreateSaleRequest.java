package com.ferreteriavm.api.sales.dto;

import com.ferreteriavm.api.sales.PaymentCondition;
import com.ferreteriavm.api.sales.SaleCurrency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.time.LocalDate;
import java.util.List;

public record CreateSaleRequest(
        @NotEmpty(message = "Debe agregar al menos un producto a la venta")
                List<@Valid CreateSaleItemRequest> items,
        List<@Valid CreateSalePaymentRequest> payments,
        PaymentCondition paymentCondition,
        Long customerId,
        SaleCurrency currency,
        LocalDate dueDate) {}
