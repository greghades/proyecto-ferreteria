package com.ferreteriavm.api.sales;

import com.ferreteriavm.api.auth.User;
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
@Table(name = "sale_items")
public class SaleItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "product_unit_id")
    private ProductUnit productUnit;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "authorized_by_user_id")
    private User authorizedByUser;

    @Column(name = "quantity_entered", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityEntered;

    @Column(name = "conversion_factor_snapshot", nullable = false, precision = 14, scale = 4)
    private BigDecimal conversionFactorSnapshot;

    @Column(name = "quantity_base", nullable = false, precision = 14, scale = 4)
    private BigDecimal quantityBase;

    @Column(name = "catalog_unit_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal catalogUnitPrice;

    @Column(name = "negotiated_unit_price", precision = 14, scale = 4)
    private BigDecimal negotiatedUnitPrice;

    @Column(name = "historical_unit_cost_base_usd", nullable = false, precision = 16, scale = 6)
    private BigDecimal historicalUnitCostBaseUsd;

    @Column(name = "effective_markup_pct", precision = 8, scale = 4)
    private BigDecimal effectiveMarkupPct;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 4)
    private BigDecimal lineTotal;

    protected SaleItem() {}

    public SaleItem(
            Product product,
            ProductUnit productUnit,
            User authorizedByUser,
            BigDecimal quantityEntered,
            BigDecimal conversionFactorSnapshot,
            BigDecimal quantityBase,
            BigDecimal catalogUnitPrice,
            BigDecimal negotiatedUnitPrice,
            BigDecimal historicalUnitCostBaseUsd,
            BigDecimal effectiveMarkupPct,
            BigDecimal lineTotal) {
        this.product = product;
        this.productUnit = productUnit;
        this.authorizedByUser = authorizedByUser;
        this.quantityEntered = quantityEntered;
        this.conversionFactorSnapshot = conversionFactorSnapshot;
        this.quantityBase = quantityBase;
        this.catalogUnitPrice = catalogUnitPrice;
        this.negotiatedUnitPrice = negotiatedUnitPrice;
        this.historicalUnitCostBaseUsd = historicalUnitCostBaseUsd;
        this.effectiveMarkupPct = effectiveMarkupPct;
        this.lineTotal = lineTotal;
    }

    void setSale(Sale sale) {
        this.sale = sale;
    }

    public Long getId() {
        return id;
    }

    public Sale getSale() {
        return sale;
    }

    public Product getProduct() {
        return product;
    }

    public ProductUnit getProductUnit() {
        return productUnit;
    }

    public User getAuthorizedByUser() {
        return authorizedByUser;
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

    public BigDecimal getCatalogUnitPrice() {
        return catalogUnitPrice;
    }

    public BigDecimal getNegotiatedUnitPrice() {
        return negotiatedUnitPrice;
    }

    public BigDecimal getHistoricalUnitCostBaseUsd() {
        return historicalUnitCostBaseUsd;
    }

    public BigDecimal getEffectiveMarkupPct() {
        return effectiveMarkupPct;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}
