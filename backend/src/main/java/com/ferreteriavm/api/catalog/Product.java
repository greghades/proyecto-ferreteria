package com.ferreteriavm.api.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "base_unit_id", nullable = false)
    private Unit baseUnit;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "reference_unit_cost_base_usd", nullable = false, precision = 16, scale = 6)
    private BigDecimal referenceUnitCostBaseUsd;

    @Column(name = "markup_pct", nullable = false, precision = 8, scale = 4)
    private BigDecimal markupPct;

    @Column(name = "sale_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal salePrice;

    @Column(name = "offer_price_usd", precision = 14, scale = 4)
    private BigDecimal offerPriceUsd;

    @Column(name = "minimum_stock", nullable = false, precision = 14, scale = 4)
    private BigDecimal minimumStock;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Product() {}

    public Product(
            Category category,
            Unit baseUnit,
            String code,
            String name,
            BigDecimal referenceUnitCostBaseUsd,
            BigDecimal markupPct,
            BigDecimal salePrice,
            BigDecimal offerPriceUsd,
            BigDecimal minimumStock) {
        Instant now = Instant.now();
        this.category = category;
        this.baseUnit = baseUnit;
        this.code = code;
        this.name = name;
        this.referenceUnitCostBaseUsd = referenceUnitCostBaseUsd;
        this.markupPct = markupPct;
        this.salePrice = salePrice;
        this.offerPriceUsd = offerPriceUsd;
        this.minimumStock = minimumStock;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public Unit getBaseUnit() {
        return baseUnit;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getReferenceUnitCostBaseUsd() {
        return referenceUnitCostBaseUsd;
    }

    public BigDecimal getMarkupPct() {
        return markupPct;
    }

    public BigDecimal getSalePrice() {
        return salePrice;
    }

    public BigDecimal getOfferPriceUsd() {
        return offerPriceUsd;
    }

    public BigDecimal getMinimumStock() {
        return minimumStock;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(
            Category category,
            Unit baseUnit,
            String code,
            String name,
            BigDecimal referenceUnitCostBaseUsd,
            BigDecimal markupPct,
            BigDecimal salePrice,
            BigDecimal offerPriceUsd,
            BigDecimal minimumStock) {
        this.category = category;
        this.baseUnit = baseUnit;
        this.code = code;
        this.name = name;
        this.referenceUnitCostBaseUsd = referenceUnitCostBaseUsd;
        this.markupPct = markupPct;
        this.salePrice = salePrice;
        this.offerPriceUsd = offerPriceUsd;
        this.minimumStock = minimumStock;
        this.updatedAt = Instant.now();
    }

    public void setActive(boolean active) {
        this.active = active;
        this.updatedAt = Instant.now();
    }

    public void applyPurchaseCost(
            BigDecimal newCostBaseUsd, BigDecimal newSalePrice, BigDecimal newOfferPriceUsd) {
        this.referenceUnitCostBaseUsd = newCostBaseUsd;
        this.salePrice = newSalePrice;
        this.offerPriceUsd = newOfferPriceUsd;
        this.updatedAt = Instant.now();
    }
}
