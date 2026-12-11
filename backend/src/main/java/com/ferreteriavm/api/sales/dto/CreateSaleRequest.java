package com.ferreteriavm.api.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CreateSaleRequest(
        @NotEmpty(message = "Debe agregar al menos un producto a la venta")
                List<@Valid CreateSaleItemRequest> items,
        @NotEmpty(message = "Debe registrar al menos un pago")
                List<@Valid CreateSalePaymentRequest> payments) {}
