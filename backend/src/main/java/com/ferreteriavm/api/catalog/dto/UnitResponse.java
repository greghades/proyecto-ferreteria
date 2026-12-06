package com.ferreteriavm.api.catalog.dto;

import com.ferreteriavm.api.catalog.Unit;

public record UnitResponse(
        Long id,
        String name,
        String abbreviation,
        boolean allowsFraction
) {
    public static UnitResponse from(Unit u) {
        return new UnitResponse(u.getId(), u.getName(), u.getAbbreviation(), u.isAllowsFraction());
    }
}
