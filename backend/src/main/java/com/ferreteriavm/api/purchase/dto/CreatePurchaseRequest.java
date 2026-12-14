package com.ferreteriavm.api.purchase.dto;

import com.ferreteriavm.api.purchase.PurchaseCurrency;
import com.ferreteriavm.api.sales.PaymentCondition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record CreatePurchaseRequest(
        @NotNull(message = "El proveedor es obligatorio") Long supplierId,
        LocalDate purchaseDate,
        @Size(max = 120, message = "La referencia del proveedor no puede exceder 120 caracteres")
                String supplierReference,
        @NotNull(message = "La moneda de la compra es obligatoria") PurchaseCurrency currency,
        @NotNull(message = "La condición de pago es obligatoria") PaymentCondition paymentCondition,
        boolean updateCatalogCost,
        LocalDate dueDate,
        @Size(max = 500, message = "Las notas no pueden exceder 500 caracteres") String notes,
        boolean confirmImmediately,
        Long paymentMethodId,
        @NotEmpty(message = "Debe agregar al menos un producto a la compra")
                List<@Valid CreatePurchaseItemRequest> items) {}
