package com.ferreteriavm.api.exchangerate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BcvQuote(
        BigDecimal rateVesPerUsd,
        LocalDate referenceDate,
        Instant sourceUpdatedAt) {}
