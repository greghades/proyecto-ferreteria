package com.ferreteriavm.api.sales.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateSalePaymentRequest(
        @NotNull(message = "El método de pago es obligatorio") Long paymentMethodId,
        @NotNull(message = "El monto del pago es obligatorio")
                @DecimalMin(value = "0.0001", message = "El monto del pago debe ser mayor a cero")
                BigDecimal amount,
        @Size(max = 120, message = "La referencia no puede exceder 120 caracteres")
                String reference) {}
