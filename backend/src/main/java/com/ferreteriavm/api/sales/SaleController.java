package com.ferreteriavm.api.sales;

import com.ferreteriavm.api.sales.dto.CancelSaleRequest;
import com.ferreteriavm.api.sales.dto.CreateSaleRequest;
import com.ferreteriavm.api.sales.dto.SaleDetailResponse;
import com.ferreteriavm.api.sales.dto.SaleSummaryResponse;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/sales")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @PostMapping
    public ResponseEntity<SaleDetailResponse> createCashSale(
            @Valid @RequestBody CreateSaleRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(saleService.createCashSale(request, currentUser));
    }

    @GetMapping
    public List<SaleSummaryResponse> listSales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) SaleStatus status) {
        return saleService.listSales(date, status);
    }

    @GetMapping("/{id}")
    public SaleDetailResponse getSaleDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return saleService.getSaleDetail(id, currentUser);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public SaleDetailResponse cancelSale(
            @PathVariable Long id,
            @Valid @RequestBody CancelSaleRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return saleService.cancelSale(id, request, currentUser);
    }
}
