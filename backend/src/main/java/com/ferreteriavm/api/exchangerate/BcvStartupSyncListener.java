package com.ferreteriavm.api.exchangerate;

import com.ferreteriavm.api.config.AppProperties;
import com.ferreteriavm.api.exchangerate.dto.BcvSyncResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class BcvStartupSyncListener {

    private static final Logger log = LoggerFactory.getLogger(BcvStartupSyncListener.class);

    private final AppProperties appProperties;
    private final ExchangeRateService exchangeRateService;

    public BcvStartupSyncListener(
            AppProperties appProperties, ExchangeRateService exchangeRateService) {
        this.appProperties = appProperties;
        this.exchangeRateService = exchangeRateService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        if (!appProperties.getBcv().isSyncOnStartup()) {
            return;
        }
        try {
            BcvSyncResponse result = exchangeRateService.syncFromBcv(null);
            if (result.synced() && result.currentRate() != null) {
                log.info("Tasa BCV sincronizada al iniciar: {} VES/USD", result.currentRate().rateVesPerUsd());
            } else {
                log.warn("Arranque offline-first: {}", result.message());
            }
        } catch (Exception ex) {
            log.warn("No se pudo sincronizar la tasa BCV al iniciar (se mantiene última tasa guardada): {}", ex.getMessage());
        }
    }
}
