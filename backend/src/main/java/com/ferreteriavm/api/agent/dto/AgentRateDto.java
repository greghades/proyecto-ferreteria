package com.ferreteriavm.api.agent.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AgentRateDto(
        BigDecimal rate,
        String source,
        LocalDate effectiveDate) {}
