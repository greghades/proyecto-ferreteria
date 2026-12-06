package com.ferreteriavm.api.exchangerate.dto;

public record BcvSyncResponse(
        boolean synced,
        boolean offlineFallback,
        String message,
        ExchangeRateResponse currentRate
) {}
