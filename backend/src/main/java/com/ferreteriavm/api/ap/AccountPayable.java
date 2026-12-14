package com.ferreteriavm.api.ap;

import com.ferreteriavm.api.purchase.Purchase;
import com.ferreteriavm.api.supplier.Supplier;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "accounts_payable")
public class AccountPayable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "purchase_id", nullable = false, unique = true)
    private Purchase purchase;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "original_amount", nullable = false, precision = 14, scale = 4)
    private BigDecimal originalAmount;

    @Column(name = "outstanding_amount", nullable = false, precision = 14, scale = 4)
    private BigDecimal outstandingAmount;

    @Column(name = "original_amount_usd", nullable = false, precision = 14, scale = 4)
    private BigDecimal originalAmountUsd;

    @Column(name = "outstanding_amount_usd", nullable = false, precision = 14, scale = 4)
    private BigDecimal outstandingAmountUsd;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountPayableStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "accountPayable")
    @OrderBy("paidAt ASC, id ASC")
    private List<SupplierPayment> payments = new ArrayList<>();

    protected AccountPayable() {}

    public AccountPayable(
            Purchase purchase,
            Supplier supplier,
            String currency,
            BigDecimal originalAmount,
            BigDecimal originalAmountUsd,
            LocalDate dueDate) {
        this.purchase = purchase;
        this.supplier = supplier;
        this.currency = currency;
        this.originalAmount = originalAmount.setScale(4, RoundingMode.HALF_UP);
        this.outstandingAmount = this.originalAmount;
        this.originalAmountUsd = originalAmountUsd.setScale(4, RoundingMode.HALF_UP);
        this.outstandingAmountUsd = this.originalAmountUsd;
        this.dueDate = dueDate;
        this.status = AccountPayableStatus.UNPAID;
        this.createdAt = Instant.now();
    }

    public void applyPayment(BigDecimal amount, BigDecimal amountReferenceUsd) {
        BigDecimal nextOutstanding =
                this.outstandingAmount.subtract(amount).setScale(4, RoundingMode.HALF_UP);
        if (nextOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
            this.outstandingAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            this.outstandingAmountUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            this.status = AccountPayableStatus.PAID;
        } else {
            this.outstandingAmount = nextOutstanding;
            if ("USD".equals(this.currency)) {
                this.outstandingAmountUsd = nextOutstanding;
            } else {
                BigDecimal nextUsd = this.outstandingAmountUsd
                        .subtract(amountReferenceUsd)
                        .setScale(4, RoundingMode.HALF_UP);
                this.outstandingAmountUsd =
                        nextUsd.compareTo(BigDecimal.ZERO) > 0
                                ? nextUsd
                                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            }
            this.status = AccountPayableStatus.PARTIALLY_PAID;
        }
    }

    public void cancel() {
        this.status = AccountPayableStatus.CANCELLED;
        this.outstandingAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        this.outstandingAmountUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    public Long getId() {
        return id;
    }

    public Purchase getPurchase() {
        return purchase;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getOriginalAmount() {
        return originalAmount;
    }

    public BigDecimal getOutstandingAmount() {
        return outstandingAmount;
    }

    public BigDecimal getOriginalAmountUsd() {
        return originalAmountUsd;
    }

    public BigDecimal getOutstandingAmountUsd() {
        return outstandingAmountUsd;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public AccountPayableStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<SupplierPayment> getPayments() {
        return payments;
    }
}
