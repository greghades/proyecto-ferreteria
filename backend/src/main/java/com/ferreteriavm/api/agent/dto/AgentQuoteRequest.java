package com.ferreteriavm.api.agent.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record AgentQuoteRequest(
        @NotEmpty(message = "Debe incluir al menos un ítem para cotizar")
        @Valid
        List<Item> items) {

    public record Item(
            @NotNull(message = "productId es obligatorio")
            Long productId,
            @NotNull(message = "quantity es obligatorio")
            @DecimalMin(value = "0.0001", message = "La cantidad debe ser mayor a cero")
            BigDecimal quantity) {}
}
