package com.ferreteriavm.api.ap;

import com.ferreteriavm.api.ap.dto.AccountPayableDetailResponse;
import com.ferreteriavm.api.ap.dto.AccountPayableSummaryResponse;
import com.ferreteriavm.api.ap.dto.RegisterSupplierPaymentRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts-payable")
@PreAuthorize("hasRole('ADMIN')")
public class AccountPayableController {

    private final AccountPayableService accountPayableService;

    public AccountPayableController(AccountPayableService accountPayableService) {
        this.accountPayableService = accountPayableService;
    }

    @GetMapping
    public List<AccountPayableSummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) AccountPayableStatus status,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "false") boolean overdueOnly,
            @RequestParam(defaultValue = "false") boolean dueSoonOnly) {
        return accountPayableService.list(
                q, supplierId, status, currency, overdueOnly, dueSoonOnly);
    }

    @GetMapping("/{id}")
    public AccountPayableDetailResponse getDetail(@PathVariable Long id) {
        return accountPayableService.getDetail(id);
    }

    @PostMapping("/{id}/payments")
    public ResponseEntity<AccountPayableDetailResponse> registerPayment(
            @PathVariable Long id,
            @Valid @RequestBody RegisterSupplierPaymentRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountPayableService.registerPayment(id, request, currentUser));
    }
}
