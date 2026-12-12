package com.ferreteriavm.api.ar;

import com.ferreteriavm.api.ar.dto.AccountReceivableDetailResponse;
import com.ferreteriavm.api.ar.dto.AccountReceivableSummaryResponse;
import com.ferreteriavm.api.ar.dto.RegisterCustomerPaymentRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts-receivable")
public class AccountReceivableController {

    private final AccountReceivableService accountReceivableService;

    public AccountReceivableController(AccountReceivableService accountReceivableService) {
        this.accountReceivableService = accountReceivableService;
    }

    @GetMapping
    public List<AccountReceivableSummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) AccountReceivableStatus status,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "false") boolean overdueOnly) {
        return accountReceivableService.list(q, customerId, status, currency, overdueOnly);
    }

    @GetMapping("/{id}")
    public AccountReceivableDetailResponse getDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return accountReceivableService.getDetail(id, currentUser);
    }

    @PostMapping("/{id}/payments")
    public ResponseEntity<AccountReceivableDetailResponse> registerPayment(
            @PathVariable Long id,
            @Valid @RequestBody RegisterCustomerPaymentRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountReceivableService.registerPayment(id, request, currentUser));
    }
}
