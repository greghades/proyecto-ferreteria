package com.ferreteriavm.api.sales;

import com.ferreteriavm.api.sales.dto.CashDailySummaryResponse;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cash-summary")
public class CashSummaryController {

    private final CashSummaryService cashSummaryService;

    public CashSummaryController(CashSummaryService cashSummaryService) {
        this.cashSummaryService = cashSummaryService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public CashDailySummaryResponse getDailySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return cashSummaryService.getDailySummary(date);
    }
}
