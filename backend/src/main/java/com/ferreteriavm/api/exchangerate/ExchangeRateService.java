package com.ferreteriavm.api.exchangerate;

import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.config.AppProperties;
import com.ferreteriavm.api.exchangerate.dto.BcvSyncResponse;
import com.ferreteriavm.api.exchangerate.dto.ExchangeRateResponse;
import com.ferreteriavm.api.exchangerate.dto.ManualExchangeRateRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExchangeRateService {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRateService.class);
    private static final String OFFLINE_MESSAGE =
            "No se pudo consultar el BCV (modo offline o servicio no disponible). Se mantiene la última tasa registrada.";

    private final ExchangeRateRepository exchangeRateRepository;
    private final BcvRateClient bcvRateClient;
    private final AuditService auditService;
    private final AppProperties appProperties;
    private final AtomicReference<Instant> lastAutoSyncAttempt = new AtomicReference<>(null);

    public ExchangeRateService(
            ExchangeRateRepository exchangeRateRepository,
            BcvRateClient bcvRateClient,
            AuditService auditService,
            AppProperties appProperties) {
        this.exchangeRateRepository = exchangeRateRepository;
        this.bcvRateClient = bcvRateClient;
        this.auditService = auditService;
        this.appProperties = appProperties;
    }

    @Transactional(readOnly = true)
    public ExchangeRateResponse getCurrentRate() {
        return exchangeRateRepository
                .findTopByOrderByRecordedAtDescIdDesc()
                .map(ExchangeRateResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("No existe ninguna tasa de cambio registrada"));
    }

    @Transactional(readOnly = true)
    public List<ExchangeRateResponse> getHistory() {
        return exchangeRateRepository.findTop50ByOrderByRecordedAtDescIdDesc().stream()
                .map(ExchangeRateResponse::from)
                .toList();
    }

    @Transactional
    public ExchangeRateResponse registerManualRate(
            ManualExchangeRateRequest request, AuthenticatedUser actor) {
        BigDecimal normalizedRate = request.rateVesPerUsd().setScale(4, RoundingMode.HALF_UP);
        LocalDate referenceDate = request.referenceDate() != null
                ? request.referenceDate()
                : LocalDate.now(HttpBcvRateClient.CARACAS_ZONE);
        Optional<ExchangeRate> previous = exchangeRateRepository.findTopByOrderByRecordedAtDescIdDesc();

        ExchangeRate saved = exchangeRateRepository.save(new ExchangeRate(
                referenceDate,
                ExchangeRateSource.MANUAL,
                normalizedRate,
                actor != null ? actor.getId() : null));

        auditService.log(
                actor != null ? actor.getId() : null,
                "EXCHANGE_RATE",
                saved.getId(),
                "MANUAL_UPDATE",
                previous.map(this::auditSnapshot).orElse(null),
                auditSnapshot(saved),
                request.reason() != null && !request.reason().isBlank()
                        ? request.reason().trim()
                        : "Registro manual de tasa USD/VES");

        return ExchangeRateResponse.from(saved);
    }

    @Transactional
    public BcvSyncResponse syncFromBcv(AuthenticatedUser actor) {
        Optional<BcvQuote> fetched = fetchSafely();
        Optional<ExchangeRate> previous = exchangeRateRepository.findTopByOrderByRecordedAtDescIdDesc();

        if (fetched.isEmpty() || fetched.get().rateVesPerUsd().compareTo(BigDecimal.ZERO) <= 0) {
            return new BcvSyncResponse(
                    false,
                    true,
                    OFFLINE_MESSAGE,
                    previous.map(ExchangeRateResponse::from).orElse(null));
        }

        BcvQuote quote = fetched.get();
        BigDecimal normalizedRate = quote.rateVesPerUsd().setScale(4, RoundingMode.HALF_UP);
        LocalDate referenceDate = quote.referenceDate() != null
                ? quote.referenceDate()
                : LocalDate.now(HttpBcvRateClient.CARACAS_ZONE);

        if (isSameBcvRate(previous, referenceDate, normalizedRate)) {
            return new BcvSyncResponse(
                    true,
                    false,
                    "La tasa BCV ya está actualizada.",
                    ExchangeRateResponse.from(previous.get()));
        }

        Long actorId = actor != null ? actor.getId() : null;
        ExchangeRate saved = exchangeRateRepository.save(
                new ExchangeRate(referenceDate, ExchangeRateSource.BCV, normalizedRate, actorId));

        auditService.log(
                actorId,
                "EXCHANGE_RATE",
                saved.getId(),
                actorId == null ? "BCV_STARTUP_SYNC" : "BCV_SYNC",
                previous.map(this::auditSnapshot).orElse(null),
                auditSnapshot(saved),
                "Sincronización BCV");

        return new BcvSyncResponse(
                true,
                false,
                "Tasa BCV actualizada correctamente.",
                ExchangeRateResponse.from(saved));
    }

    @Transactional
    public BcvSyncResponse autoSyncFromBcv(AuthenticatedUser actor) {
        Optional<ExchangeRate> previous = exchangeRateRepository.findTopByOrderByRecordedAtDescIdDesc();
        LocalDate todayCaracas = LocalDate.now(HttpBcvRateClient.CARACAS_ZONE);

        if (previous.isPresent()
                && previous.get().getSource() == ExchangeRateSource.MANUAL
                && todayCaracas.equals(previous.get().getReferenceDate())) {
            return new BcvSyncResponse(
                    false,
                    false,
                    "Se mantiene la tasa manual registrada para hoy.",
                    ExchangeRateResponse.from(previous.get()));
        }

        long cooldownSeconds = Math.max(0L, appProperties.getBcv().getAutoSyncCooldownSeconds());
        Instant now = Instant.now();
        Instant lastAttempt = lastAutoSyncAttempt.get();
        if (cooldownSeconds > 0
                && lastAttempt != null
                && Duration.between(lastAttempt, now).getSeconds() < cooldownSeconds) {
            return new BcvSyncResponse(
                    false,
                    false,
                    "La tasa BCV fue verificada recientemente.",
                    previous.map(ExchangeRateResponse::from).orElse(null));
        }

        lastAutoSyncAttempt.set(now);

        Optional<BcvQuote> fetched = fetchSafely();
        if (fetched.isEmpty() || fetched.get().rateVesPerUsd().compareTo(BigDecimal.ZERO) <= 0) {
            return new BcvSyncResponse(
                    false,
                    true,
                    OFFLINE_MESSAGE,
                    previous.map(ExchangeRateResponse::from).orElse(null));
        }

        BcvQuote quote = fetched.get();
        BigDecimal normalizedRate = quote.rateVesPerUsd().setScale(4, RoundingMode.HALF_UP);
        LocalDate referenceDate = quote.referenceDate() != null
                ? quote.referenceDate()
                : todayCaracas;

        if (isSameBcvRate(previous, referenceDate, normalizedRate)) {
            return new BcvSyncResponse(
                    false,
                    false,
                    "La tasa BCV ya está actualizada.",
                    ExchangeRateResponse.from(previous.get()));
        }

        Long actorId = actor != null ? actor.getId() : null;
        ExchangeRate saved = exchangeRateRepository.save(
                new ExchangeRate(referenceDate, ExchangeRateSource.BCV, normalizedRate, actorId));

        auditService.log(
                actorId,
                "EXCHANGE_RATE",
                saved.getId(),
                "BCV_AUTO_SYNC",
                previous.map(this::auditSnapshot).orElse(null),
                auditSnapshot(saved),
                "Sincronización automática BCV");

        return new BcvSyncResponse(
                true,
                false,
                "Tasa BCV actualizada automáticamente.",
                ExchangeRateResponse.from(saved));
    }

    public void resetAutoSyncCooldownForTesting() {
        lastAutoSyncAttempt.set(null);
    }

    private Optional<BcvQuote> fetchSafely() {
        try {
            return bcvRateClient.fetchCurrentUsdQuote();
        } catch (Exception ex) {
            log.warn("Fallo consultando tasa BCV (se conserva última tasa registrada): {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private boolean isSameBcvRate(
            Optional<ExchangeRate> previous, LocalDate referenceDate, BigDecimal normalizedRate) {
        if (previous.isEmpty()) {
            return false;
        }
        ExchangeRate latest = previous.get();
        return latest.getSource() == ExchangeRateSource.BCV
                && referenceDate.equals(latest.getReferenceDate())
                && latest.getRateVesPerUsd().compareTo(normalizedRate) == 0;
    }

    private Map<String, Object> auditSnapshot(ExchangeRate rate) {
        return Map.of(
                "id", rate.getId(),
                "referenceDate", rate.getReferenceDate().toString(),
                "source", rate.getSource().name(),
                "rateVesPerUsd", rate.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP).toPlainString());
    }
}
