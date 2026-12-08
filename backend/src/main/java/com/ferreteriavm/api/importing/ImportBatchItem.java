package com.ferreteriavm.api.importing;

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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "import_batch_items")
public class ImportBatchItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private ImportBatch batch;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ImportItemStatus status;

    @Column(name = "raw_code", length = 64)
    private String rawCode;

    @Column(name = "resolved_code", length = 64)
    private String resolvedCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "product_name", length = 200)
    private String productName;

    @Column(name = "category_name", length = 100)
    private String categoryName;

    @Column(name = "base_unit_abbreviation", length = 16)
    private String baseUnitAbbreviation;

    @Column(name = "initial_stock", nullable = false, precision = 14, scale = 4)
    private BigDecimal initialStock;

    @Column(name = "price_pending", nullable = false)
    private boolean pricePending;

    @Column(name = "detail_message", length = 500)
    private String detailMessage;

    protected ImportBatchItem() {}

    public ImportBatchItem(
            ImportBatch batch,
            int rowNumber,
            ImportItemStatus status,
            String rawCode,
            String resolvedCode,
            Product product,
            String productName,
            String categoryName,
            String baseUnitAbbreviation,
            BigDecimal initialStock,
            boolean pricePending,
            String detailMessage) {
        this.batch = batch;
        this.rowNumber = rowNumber;
        this.status = status;
        this.rawCode = rawCode;
        this.resolvedCode = resolvedCode;
        this.product = product;
        this.productName = productName;
        this.categoryName = categoryName;
        this.baseUnitAbbreviation = baseUnitAbbreviation;
        this.initialStock = (initialStock != null ? initialStock : BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
        this.pricePending = pricePending;
        this.detailMessage = detailMessage != null && detailMessage.length() > 500
                ? detailMessage.substring(0, 500)
                : detailMessage;
    }

    public Long getId() {
        return id;
    }

    public ImportBatch getBatch() {
        return batch;
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public ImportItemStatus getStatus() {
        return status;
    }

    public String getRawCode() {
        return rawCode;
    }

    public String getResolvedCode() {
        return resolvedCode;
    }

    public Product getProduct() {
        return product;
    }

    public String getProductName() {
        return productName;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public String getBaseUnitAbbreviation() {
        return baseUnitAbbreviation;
    }

    public BigDecimal getInitialStock() {
        return initialStock;
    }

    public boolean isPricePending() {
        return pricePending;
    }

    public String getDetailMessage() {
        return detailMessage;
    }
}
