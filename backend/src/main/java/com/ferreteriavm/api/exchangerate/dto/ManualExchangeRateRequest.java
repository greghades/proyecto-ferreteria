package com.ferreteriavm.api.exchangerate.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ManualExchangeRateRequest(
        @NotNull(message = "La tasa es obligatoria")
        @DecimalMin(value = "0.0001", message = "La tasa debe ser mayor que cero")
        BigDecimal rateVesPerUsd,
        LocalDate referenceDate,
        String reason
) {}
