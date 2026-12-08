package com.ferreteriavm.api.inventory.dto;

import com.ferreteriavm.api.inventory.InventoryMovement;
import com.ferreteriavm.api.inventory.MovementReferenceType;
import com.ferreteriavm.api.inventory.MovementType;
import java.math.BigDecimal;
import java.time.Instant;

public record InventoryMovementResponse(
        Long id,
        Long productId,
        String productCode,
        String productName,
        String baseUnitAbbreviation,
        MovementType movementType,
        MovementReferenceType referenceType,
        Long referenceId,
        BigDecimal quantityBaseSigned,
        BigDecimal quantityBefore,
        BigDecimal quantityAfter,
        String reason,
        Long userId,
        String userFullName,
        Instant occurredAt
) {
    public static InventoryMovementResponse from(InventoryMovement movement) {
        return new InventoryMovementResponse(
                movement.getId(),
                movement.getProduct().getId(),
                movement.getProduct().getCode(),
                movement.getProduct().getName(),
                movement.getProduct().getBaseUnit().getAbbreviation(),
                movement.getMovementType(),
                movement.getReferenceType(),
                movement.getReferenceId(),
                movement.getQuantityBaseSigned(),
                movement.getQuantityBefore(),
                movement.getQuantityAfter(),
                movement.getReason(),
                movement.getUser().getId(),
                movement.getUser().getFullName(),
                movement.getOccurredAt());
    }
}
