package com.ferreteriavm.api.inventory;

import com.ferreteriavm.api.catalog.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "product_stock")
public class ProductStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    private Product product;

    @Column(name = "quantity_base", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityBase;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProductStock() {}

    ProductStock(Product product, BigDecimal quantityBase) {
        this.product = product;
        this.quantityBase = normalize(quantityBase);
    }

    @PrePersist
    void onCreate() {
        this.updatedAt = Instant.now();
        if (this.quantityBase == null) {
            this.quantityBase = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Mutador encapsulado a nivel de paquete; toda mutación pasa por InventoryService. */
    void updateQuantityBase(BigDecimal newQuantityBase) {
        this.quantityBase = normalize(newQuantityBase);
    }

    private static BigDecimal normalize(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public BigDecimal getQuantityBase() {
        return quantityBase;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
