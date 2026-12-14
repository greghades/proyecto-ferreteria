package com.ferreteriavm.api.supplier.dto;

import com.ferreteriavm.api.supplier.Supplier;
import java.time.Instant;

public record SupplierResponse(
        Long id,
        String name,
        String documentId,
        String contactName,
        String phone,
        String email,
        String address,
        String notes,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static SupplierResponse from(Supplier s) {
        return new SupplierResponse(
                s.getId(),
                s.getName(),
                s.getDocumentId(),
                s.getContactName(),
                s.getPhone(),
                s.getEmail(),
                s.getAddress(),
                s.getNotes(),
                s.isActive(),
                s.getCreatedAt(),
                s.getUpdatedAt());
    }
}
