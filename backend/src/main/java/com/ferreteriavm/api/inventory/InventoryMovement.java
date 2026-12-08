package com.ferreteriavm.api.inventory;

import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.catalog.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 20)
    private MovementType movementType;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type", nullable = false, length = 20)
    private MovementReferenceType referenceType;

    @Column(name = "reference_id")
    private Long referenceId;

    @Column(name = "quantity_base_signed", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityBaseSigned;

    @Column(name = "quantity_before", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityBefore;

    @Column(name = "quantity_after", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityAfter;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected InventoryMovement() {}

    InventoryMovement(
            Product product,
            User user,
            MovementType movementType,
            MovementReferenceType referenceType,
            Long referenceId,
            BigDecimal quantityBaseSigned,
            BigDecimal quantityBefore,
            BigDecimal quantityAfter,
            String reason) {
        this.product = product;
        this.user = user;
        this.movementType = movementType;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.quantityBaseSigned = quantityBaseSigned.setScale(4, RoundingMode.HALF_UP);
        this.quantityBefore = quantityBefore.setScale(4, RoundingMode.HALF_UP);
        this.quantityAfter = quantityAfter.setScale(4, RoundingMode.HALF_UP);
        this.reason = reason;
    }

    @PrePersist
    void onCreate() {
        if (this.occurredAt == null) {
            this.occurredAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public User getUser() {
        return user;
    }

    public MovementType getMovementType() {
        return movementType;
    }

    public MovementReferenceType getReferenceType() {
        return referenceType;
    }

    public Long getReferenceId() {
        return referenceId;
    }

    public BigDecimal getQuantityBaseSigned() {
        return quantityBaseSigned;
    }

    public BigDecimal getQuantityBefore() {
        return quantityBefore;
    }

    public BigDecimal getQuantityAfter() {
        return quantityAfter;
    }

    public String getReason() {
        return reason;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
