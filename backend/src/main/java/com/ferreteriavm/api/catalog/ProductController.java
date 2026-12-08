package com.ferreteriavm.api.catalog;

import com.ferreteriavm.api.catalog.dto.ProductRequest;
import com.ferreteriavm.api.catalog.dto.ProductResponse;
import com.ferreteriavm.api.catalog.dto.ProductStatusRequest;
import com.ferreteriavm.api.catalog.dto.ProductUnitRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public List<ProductResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean pricePending,
            @RequestParam(required = false) Boolean lowStock,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.listProducts(
                q, categoryId, pricePending, lowStock, includeInactive, isAdmin(currentUser));
    }

    @GetMapping("/{id}")
    public ProductResponse getById(
            @PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.getProduct(id, isAdmin(currentUser));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse create(
            @Valid @RequestBody ProductRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.createProduct(request, currentUser);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse update(
            @PathVariable Long id,
            @Valid @RequestBody ProductRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.updateProduct(id, request, currentUser);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody ProductStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.updateStatus(id, request, currentUser);
    }

    @PostMapping("/{id}/units")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse addUnit(
            @PathVariable Long id,
            @Valid @RequestBody ProductUnitRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.addProductUnit(id, request, currentUser);
    }

    @PutMapping("/{id}/units/{productUnitId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse updateUnit(
            @PathVariable Long id,
            @PathVariable Long productUnitId,
            @Valid @RequestBody ProductUnitRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return productService.updateProductUnit(id, productUnitId, request, currentUser);
    }

    @DeleteMapping("/{id}/units/{productUnitId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteUnit(
            @PathVariable Long id,
            @PathVariable Long productUnitId,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        productService.deleteProductUnit(id, productUnitId, currentUser);
    }

    private boolean isAdmin(AuthenticatedUser currentUser) {
        return currentUser != null && "ADMIN".equals(currentUser.getRole());
    }
}
