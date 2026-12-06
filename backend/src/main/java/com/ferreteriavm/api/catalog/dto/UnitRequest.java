package com.ferreteriavm.api.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UnitRequest(
        @NotBlank(message = "El nombre de la unidad es obligatorio")
        @Size(max = 64, message = "El nombre no puede superar 64 caracteres")
        String name,
        @NotBlank(message = "La abreviatura es obligatoria")
        @Size(max = 16, message = "La abreviatura no puede superar 16 caracteres")
        String abbreviation,
        Boolean allowsFraction
) {}
