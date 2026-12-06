package com.ferreteriavm.api.catalog.dto;

import jakarta.validation.constraints.NotNull;

public record ProductStatusRequest(
        @NotNull(message = "El estado isActive es obligatorio")
        Boolean isActive
) {}
