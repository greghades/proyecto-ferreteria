package com.ferreteriavm.api.supplier;

import com.ferreteriavm.api.security.AuthenticatedUser;
import com.ferreteriavm.api.supplier.dto.SupplierRequest;
import com.ferreteriavm.api.supplier.dto.SupplierResponse;
import com.ferreteriavm.api.supplier.dto.SupplierStatusRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/suppliers")
@PreAuthorize("hasRole('ADMIN')")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @GetMapping
    public List<SupplierResponse> listSuppliers(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return supplierService.search(q, includeInactive);
    }

    @GetMapping("/{id}")
    public SupplierResponse getSupplier(@PathVariable Long id) {
        return supplierService.getById(id);
    }

    @PostMapping
    public ResponseEntity<SupplierResponse> createSupplier(
            @Valid @RequestBody SupplierRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supplierService.create(request, currentUser));
    }

    @PutMapping("/{id}")
    public SupplierResponse updateSupplier(
            @PathVariable Long id,
            @Valid @RequestBody SupplierRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return supplierService.update(id, request, currentUser);
    }

    @PatchMapping("/{id}/status")
    public SupplierResponse updateStatus(
            @PathVariable Long id,
            @RequestBody SupplierStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return supplierService.updateStatus(id, request.active(), currentUser);
    }
}
