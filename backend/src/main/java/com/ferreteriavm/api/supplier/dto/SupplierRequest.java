package com.ferreteriavm.api.supplier.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotBlank(message = "El nombre del proveedor es obligatorio")
                @Size(max = 160, message = "El nombre no puede exceder 160 caracteres")
                String name,
        @Size(max = 32, message = "El documento no puede exceder 32 caracteres")
                String documentId,
        @Size(max = 120, message = "El contacto no puede exceder 120 caracteres")
                String contactName,
        @Size(max = 40, message = "El teléfono no puede exceder 40 caracteres")
                String phone,
        @Email(message = "El correo electrónico no es válido")
                @Size(max = 120, message = "El correo no puede exceder 120 caracteres")
                String email,
        @Size(max = 300, message = "La dirección no puede exceder 300 caracteres")
                String address,
        @Size(max = 500, message = "Las notas no pueden exceder 500 caracteres")
                String notes) {}
