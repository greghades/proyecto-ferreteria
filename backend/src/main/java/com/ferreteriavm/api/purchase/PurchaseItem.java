package com.ferreteriavm.api.purchase;

import com.ferreteriavm.api.catalog.Product;
import com.ferreteriavm.api.catalog.ProductUnit;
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
@Table(name = "purchase_items")
public class PurchaseItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_id", nullable = false)
    private Purchase purchase;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "product_unit_id")
    private ProductUnit productUnit;

    @Column(name = "quantity_entered", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityEntered;

    @Column(name = "conversion_factor_snapshot", nullable = false, precision = 14, scale = 4)
    private BigDecimal conversionFactorSnapshot;

    @Column(name = "quantity_base", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityBase;

    @Column(name = "unit_cost", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "unit_cost_base_usd", nullable = false, precision = 16, scale = 6)
    private BigDecimal unitCostBaseUsd;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 4)
    private BigDecimal lineTotal;

    protected PurchaseItem() {}

    public PurchaseItem(
            Product product,
            ProductUnit productUnit,
            BigDecimal quantityEntered,
            BigDecimal conversionFactorSnapshot,
            BigDecimal quantityBase,
            BigDecimal unitCost,
            BigDecimal unitCostBaseUsd,
            BigDecimal lineTotal) {
        this.product = product;
        this.productUnit = productUnit;
        this.quantityEntered = quantityEntered;
        this.conversionFactorSnapshot = conversionFactorSnapshot;
        this.quantityBase = quantityBase;
        this.unitCost = unitCost;
        this.unitCostBaseUsd = unitCostBaseUsd;
        this.lineTotal = lineTotal;
    }

    void setPurchase(Purchase purchase) {
        this.purchase = purchase;
    }

    public Long getId() {
        return id;
    }

    public Purchase getPurchase() {
        return purchase;
    }

    public Product getProduct() {
        return product;
    }

    public ProductUnit getProductUnit() {
        return productUnit;
    }

    public BigDecimal getQuantityEntered() {
        return quantityEntered;
    }

    public BigDecimal getConversionFactorSnapshot() {
        return conversionFactorSnapshot;
    }

    public BigDecimal getQuantityBase() {
        return quantityBase;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public BigDecimal getUnitCostBaseUsd() {
        return unitCostBaseUsd;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}
