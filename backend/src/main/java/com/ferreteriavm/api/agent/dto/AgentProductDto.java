package com.ferreteriavm.api.agent.dto;

import java.math.BigDecimal;

/**
 * Proyección pública de producto para el agente IA (sin costos ni márgenes).
 */
public record AgentProductDto(
        Long id,
        String code,
        String name,
        String categoryName,
        String baseUnitName,
        BigDecimal salePriceUsd,
        BigDecimal salePriceVes,
        BigDecimal offerPriceUsd,
        BigDecimal stockBase,
        boolean allowFractional) {}
