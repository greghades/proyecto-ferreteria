package com.ferreteriavm.api.customer.dto;

import com.ferreteriavm.api.customer.Customer;
import java.time.Instant;

public record CustomerResponse(
        Long id,
        String name,
        String documentId,
        String phone,
        String email,
        String address,
        String notes,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getDocumentId(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getAddress(),
                customer.getNotes(),
                customer.isActive(),
                customer.getCreatedAt(),
                customer.getUpdatedAt());
    }
}
