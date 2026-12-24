package com.ferreteriavm.api.agent.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AgentAdminSummaryDto(
        LocalDate date,
        BigDecimal exchangeRateVesPerUsd,
        int confirmedSalesCount,
        BigDecimal totalSalesUsd,
        BigDecimal totalSalesVes,
        int lowStockCount,
        List<LowStockItem> lowStockProducts,
        int overdueArCount,
        int pendingArCount,
        int overdueApCount,
        int dueSoonApCount) {

    public record LowStockItem(
            Long id,
            String code,
            String name,
            BigDecimal currentStock,
            BigDecimal minimumStock,
            String baseUnitName) {}
}
