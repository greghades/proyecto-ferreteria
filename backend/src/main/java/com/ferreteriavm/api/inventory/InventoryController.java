package com.ferreteriavm.api.inventory;

import com.ferreteriavm.api.inventory.dto.InventoryMovementResponse;
import com.ferreteriavm.api.inventory.dto.LowStockAlertResponse;
import com.ferreteriavm.api.inventory.dto.ManualMovementRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
@PreAuthorize("hasRole('ADMIN')")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/movements")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryMovementResponse recordManualMovement(
            @Valid @RequestBody ManualMovementRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return inventoryService.recordManualMovement(request, currentUser);
    }

    @GetMapping("/movements")
    public List<InventoryMovementResponse> listMovements(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) MovementType movementType,
            @RequestParam(required = false) MovementReferenceType referenceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return inventoryService.listMovements(q, productId, movementType, referenceType, from, to);
    }

    @GetMapping("/low-stock")
    public List<LowStockAlertResponse> listLowStockAlerts() {
        return inventoryService.listLowStockAlerts();
    }
}
