package com.ferreteriavm.api.exchangerate.dto;

import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.exchangerate.ExchangeRateSource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

public record ExchangeRateResponse(
        Long id,
        LocalDate referenceDate,
        ExchangeRateSource source,
        BigDecimal rateVesPerUsd,
        Instant recordedAt,
        Long createdByUserId
) {
    public static ExchangeRateResponse from(ExchangeRate entity) {
        return new ExchangeRateResponse(
                entity.getId(),
                entity.getReferenceDate(),
                entity.getSource(),
                entity.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP),
                entity.getRecordedAt(),
                entity.getCreatedByUserId());
    }
}
