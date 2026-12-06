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

@Entity
@Table(name = "product_units")
public class ProductUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Column(name = "conversion_factor_to_base", nullable = false, precision = 14, scale = 4)
    private BigDecimal conversionFactorToBase;

    @Column(name = "can_purchase", nullable = false)
    private boolean canPurchase = true;

    @Column(name = "can_sell", nullable = false)
    private boolean canSell = true;

    @Column(name = "allows_fraction", nullable = false)
    private boolean allowsFraction;

    protected ProductUnit() {}

    public ProductUnit(
            Product product,
            Unit unit,
            BigDecimal conversionFactorToBase,
            boolean canPurchase,
            boolean canSell,
            boolean allowsFraction) {
        this.product = product;
        this.unit = unit;
        this.conversionFactorToBase = conversionFactorToBase;
        this.canPurchase = canPurchase;
        this.canSell = canSell;
        this.allowsFraction = allowsFraction;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public Unit getUnit() {
        return unit;
    }

    public BigDecimal getConversionFactorToBase() {
        return conversionFactorToBase;
    }

    public boolean isCanPurchase() {
        return canPurchase;
    }

    public boolean isCanSell() {
        return canSell;
    }

    public boolean isAllowsFraction() {
        return allowsFraction;
    }

    public void update(
            Unit unit,
            BigDecimal conversionFactorToBase,
            boolean canPurchase,
            boolean canSell,
            boolean allowsFraction) {
        this.unit = unit;
        this.conversionFactorToBase = conversionFactorToBase;
        this.canPurchase = canPurchase;
        this.canSell = canSell;
        this.allowsFraction = allowsFraction;
    }
}
