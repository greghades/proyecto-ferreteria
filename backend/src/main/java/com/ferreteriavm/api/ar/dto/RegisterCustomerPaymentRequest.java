package com.ferreteriavm.api.ar.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record RegisterCustomerPaymentRequest(
        @NotNull(message = "El método de pago es obligatorio") Long paymentMethodId,
        @NotNull(message = "El monto del abono es obligatorio")
                @DecimalMin(value = "0.0001", message = "El monto del abono debe ser mayor a cero")
                BigDecimal amount,
        @Size(max = 120, message = "La referencia no puede exceder 120 caracteres")
                String reference) {}
