package com.ferreteriavm.api.exchangerate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "exchange_rates")
public class ExchangeRate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference_date", nullable = false)
    private LocalDate referenceDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ExchangeRateSource source;

    @Column(name = "rate_ves_per_usd", nullable = false, precision = 14, scale = 4)
    private BigDecimal rateVesPerUsd;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt = Instant.now();

    @Column(name = "created_by_user_id")
    private Long createdByUserId;

    protected ExchangeRate() {}

    public ExchangeRate(
            LocalDate referenceDate,
            ExchangeRateSource source,
            BigDecimal rateVesPerUsd,
            Long createdByUserId) {
        this.referenceDate = referenceDate;
        this.source = source;
        this.rateVesPerUsd = rateVesPerUsd;
        this.recordedAt = Instant.now();
        this.createdByUserId = createdByUserId;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getReferenceDate() {
        return referenceDate;
    }

    public ExchangeRateSource getSource() {
        return source;
    }

    public BigDecimal getRateVesPerUsd() {
        return rateVesPerUsd;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public Long getCreatedByUserId() {
        return createdByUserId;
    }
}
