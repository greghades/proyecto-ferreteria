package com.ferreteriavm.api.purchase;

import com.ferreteriavm.api.purchase.dto.CancelPurchaseRequest;
import com.ferreteriavm.api.purchase.dto.ConfirmPurchaseRequest;
import com.ferreteriavm.api.purchase.dto.CreatePurchaseRequest;
import com.ferreteriavm.api.purchase.dto.PurchaseDetailResponse;
import com.ferreteriavm.api.purchase.dto.PurchaseSummaryResponse;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/purchases")
@PreAuthorize("hasRole('ADMIN')")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping
    public List<PurchaseSummaryResponse> listPurchases(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) PurchaseStatus status) {
        return purchaseService.list(q, supplierId, status);
    }

    @GetMapping("/{id}")
    public PurchaseDetailResponse getPurchaseDetail(@PathVariable Long id) {
        return purchaseService.getDetail(id);
    }

    @PostMapping
    public ResponseEntity<PurchaseDetailResponse> createPurchase(
            @Valid @RequestBody CreatePurchaseRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(purchaseService.create(request, currentUser));
    }

    @PutMapping("/{id}")
    public PurchaseDetailResponse updateDraft(
            @PathVariable Long id,
            @Valid @RequestBody CreatePurchaseRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return purchaseService.updateDraft(id, request, currentUser);
    }

    @PostMapping("/{id}/confirm")
    public PurchaseDetailResponse confirmPurchase(
            @PathVariable Long id,
            @RequestBody(required = false) ConfirmPurchaseRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return purchaseService.confirm(id, request, currentUser);
    }

    @PostMapping("/{id}/cancel")
    public PurchaseDetailResponse cancelPurchase(
            @PathVariable Long id,
            @Valid @RequestBody CancelPurchaseRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return purchaseService.cancel(id, request, currentUser);
    }
}
