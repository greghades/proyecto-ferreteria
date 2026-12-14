package com.ferreteriavm.api.purchase;

import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.sales.PaymentCondition;
import com.ferreteriavm.api.supplier.Supplier;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchases")
public class Purchase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "purchase_number", nullable = false, unique = true, length = 32)
    private String purchaseNumber;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private User createdByUser;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "confirmed_by_user_id")
    private User confirmedByUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exchange_rate_id", nullable = false)
    private ExchangeRate exchangeRate;

    @Column(name = "purchase_date", nullable = false)
    private LocalDate purchaseDate;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Column(name = "supplier_reference", length = 120)
    private String supplierReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private PurchaseCurrency currency;

    @Column(name = "exchange_rate_value", nullable = false, precision = 14, scale = 4)
    private BigDecimal exchangeRateValue;

    @Column(name = "exchange_rate_source", nullable = false, length = 16)
    private String exchangeRateSource;

    @Column(name = "total_original_amount", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalOriginalAmount;

    @Column(name = "total_amount_usd", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalAmountUsd;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_condition", nullable = false, length = 16)
    private PaymentCondition paymentCondition;

    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_status", nullable = false, length = 16)
    private PurchaseStatus purchaseStatus;

    @Column(name = "update_catalog_cost", nullable = false)
    private boolean updateCatalogCost;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(length = 500)
    private String notes;

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PurchaseItem> items = new ArrayList<>();

    protected Purchase() {}

    public Purchase(
            String purchaseNumber,
            Supplier supplier,
            User createdByUser,
            ExchangeRate exchangeRate,
            LocalDate purchaseDate,
            Instant registeredAt,
            String supplierReference,
            PurchaseCurrency currency,
            BigDecimal exchangeRateValue,
            String exchangeRateSource,
            BigDecimal totalOriginalAmount,
            BigDecimal totalAmountUsd,
            PaymentCondition paymentCondition,
            boolean updateCatalogCost,
            LocalDate dueDate,
            String notes) {
        this.purchaseNumber = purchaseNumber;
        this.supplier = supplier;
        this.createdByUser = createdByUser;
        this.exchangeRate = exchangeRate;
        this.purchaseDate = purchaseDate;
        this.registeredAt = registeredAt;
        this.supplierReference = supplierReference;
        this.currency = currency;
        this.exchangeRateValue = exchangeRateValue;
        this.exchangeRateSource = exchangeRateSource;
        this.totalOriginalAmount = totalOriginalAmount;
        this.totalAmountUsd = totalAmountUsd;
        this.paymentCondition = paymentCondition;
        this.purchaseStatus = PurchaseStatus.DRAFT;
        this.updateCatalogCost = updateCatalogCost;
        this.dueDate = dueDate;
        this.notes = notes;
    }

    public void updateDraft(
            Supplier supplier,
            ExchangeRate exchangeRate,
            LocalDate purchaseDate,
            String supplierReference,
            PurchaseCurrency currency,
            BigDecimal exchangeRateValue,
            String exchangeRateSource,
            BigDecimal totalOriginalAmount,
            BigDecimal totalAmountUsd,
            PaymentCondition paymentCondition,
            boolean updateCatalogCost,
            LocalDate dueDate,
            String notes) {
        this.supplier = supplier;
        this.exchangeRate = exchangeRate;
        this.purchaseDate = purchaseDate;
        this.supplierReference = supplierReference;
        this.currency = currency;
        this.exchangeRateValue = exchangeRateValue;
        this.exchangeRateSource = exchangeRateSource;
        this.totalOriginalAmount = totalOriginalAmount;
        this.totalAmountUsd = totalAmountUsd;
        this.paymentCondition = paymentCondition;
        this.updateCatalogCost = updateCatalogCost;
        this.dueDate = dueDate;
        this.notes = notes;
    }

    public void clearItems() {
        this.items.clear();
    }

    public void addItem(PurchaseItem item) {
        item.setPurchase(this);
        this.items.add(item);
    }

    public void confirm(User confirmedBy, Instant confirmedAt) {
        this.confirmedByUser = confirmedBy;
        this.confirmedAt = confirmedAt;
        this.purchaseStatus = PurchaseStatus.CONFIRMED;
    }

    public void cancel(Instant cancelledAt, String reason) {
        this.cancelledAt = cancelledAt;
        this.cancellationReason = reason;
        this.purchaseStatus = PurchaseStatus.CANCELLED;
    }

    public Long getId() {
        return id;
    }

    public String getPurchaseNumber() {
        return purchaseNumber;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public User getCreatedByUser() {
        return createdByUser;
    }

    public User getConfirmedByUser() {
        return confirmedByUser;
    }

    public ExchangeRate getExchangeRate() {
        return exchangeRate;
    }

    public LocalDate getPurchaseDate() {
        return purchaseDate;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public String getSupplierReference() {
        return supplierReference;
    }

    public PurchaseCurrency getCurrency() {
        return currency;
    }

    public BigDecimal getExchangeRateValue() {
        return exchangeRateValue;
    }

    public String getExchangeRateSource() {
        return exchangeRateSource;
    }

    public BigDecimal getTotalOriginalAmount() {
        return totalOriginalAmount;
    }

    public BigDecimal getTotalAmountUsd() {
        return totalAmountUsd;
    }

    public PaymentCondition getPaymentCondition() {
        return paymentCondition;
    }

    public PurchaseStatus getPurchaseStatus() {
        return purchaseStatus;
    }

    public boolean isUpdateCatalogCost() {
        return updateCatalogCost;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public String getNotes() {
        return notes;
    }

    public List<PurchaseItem> getItems() {
        return items;
    }
}
