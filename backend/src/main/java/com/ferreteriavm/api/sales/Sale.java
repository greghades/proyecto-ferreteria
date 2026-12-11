package com.ferreteriavm.api.sales;

import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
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
@Table(name = "sales")
public class Sale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "receipt_number", nullable = false, unique = true, length = 32)
    private String receiptNumber;

    @Column(name = "customer_id")
    private Long customerId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private User createdByUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exchange_rate_id", nullable = false)
    private ExchangeRate exchangeRate;

    @Column(name = "sale_date", nullable = false)
    private LocalDate saleDate;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SaleCurrency currency;

    @Column(name = "exchange_rate_value", nullable = false, precision = 14, scale = 4)
    private BigDecimal exchangeRateValue;

    @Column(name = "total_original_amount", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalOriginalAmount;

    @Column(name = "total_amount_usd", nullable = false, precision = 14, scale = 4)
    private BigDecimal totalAmountUsd;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_condition", nullable = false, length = 16)
    private PaymentCondition paymentCondition;

    @Enumerated(EnumType.STRING)
    @Column(name = "sale_status", nullable = false, length = 16)
    private SaleStatus saleStatus;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<SaleItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<SalePayment> payments = new ArrayList<>();

    protected Sale() {}

    public Sale(
            String receiptNumber,
            Long customerId,
            User createdByUser,
            ExchangeRate exchangeRate,
            LocalDate saleDate,
            Instant registeredAt,
            SaleCurrency currency,
            BigDecimal exchangeRateValue,
            BigDecimal totalOriginalAmount,
            BigDecimal totalAmountUsd,
            PaymentCondition paymentCondition) {
        this.receiptNumber = receiptNumber;
        this.customerId = customerId;
        this.createdByUser = createdByUser;
        this.exchangeRate = exchangeRate;
        this.saleDate = saleDate;
        this.registeredAt = registeredAt;
        this.currency = currency;
        this.exchangeRateValue = exchangeRateValue;
        this.totalOriginalAmount = totalOriginalAmount;
        this.totalAmountUsd = totalAmountUsd;
        this.paymentCondition = paymentCondition;
        this.saleStatus = SaleStatus.CONFIRMED;
    }

    public void addItem(SaleItem item) {
        item.setSale(this);
        this.items.add(item);
    }

    public void addPayment(SalePayment payment) {
        payment.setSale(this);
        this.payments.add(payment);
    }

    public void cancel(Instant cancelledAt, String reason) {
        this.saleStatus = SaleStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
        this.cancellationReason = reason;
    }

    public Long getId() {
        return id;
    }

    public String getReceiptNumber() {
        return receiptNumber;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public User getCreatedByUser() {
        return createdByUser;
    }

    public ExchangeRate getExchangeRate() {
        return exchangeRate;
    }

    public LocalDate getSaleDate() {
        return saleDate;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public SaleCurrency getCurrency() {
        return currency;
    }

    public BigDecimal getExchangeRateValue() {
        return exchangeRateValue;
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

    public SaleStatus getSaleStatus() {
        return saleStatus;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public List<SaleItem> getItems() {
        return items;
    }

    public List<SalePayment> getPayments() {
        return payments;
    }
}
