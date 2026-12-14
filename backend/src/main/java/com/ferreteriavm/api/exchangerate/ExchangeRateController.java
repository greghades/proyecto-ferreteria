package com.ferreteriavm.api.exchangerate;

import com.ferreteriavm.api.exchangerate.dto.BcvSyncResponse;
import com.ferreteriavm.api.exchangerate.dto.ExchangeRateResponse;
import com.ferreteriavm.api.exchangerate.dto.ManualExchangeRateRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/exchange-rates")
public class ExchangeRateController {

    private final ExchangeRateService exchangeRateService;

    public ExchangeRateController(ExchangeRateService exchangeRateService) {
        this.exchangeRateService = exchangeRateService;
    }

    @GetMapping("/current")
    public ExchangeRateResponse current() {
        return exchangeRateService.getCurrentRate();
    }

    @GetMapping("/history")
    public List<ExchangeRateResponse> history() {
        return exchangeRateService.getHistory();
    }

    @PostMapping("/manual")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ExchangeRateResponse registerManual(
            @Valid @RequestBody ManualExchangeRateRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return exchangeRateService.registerManualRate(request, currentUser);
    }

    @PostMapping("/sync-bcv")
    @PreAuthorize("hasRole('ADMIN')")
    public BcvSyncResponse syncBcv(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return exchangeRateService.syncFromBcv(currentUser);
    }

    @PostMapping("/sync-bcv/auto")
    public BcvSyncResponse autoSyncBcv(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return exchangeRateService.autoSyncFromBcv(currentUser);
    }
}
