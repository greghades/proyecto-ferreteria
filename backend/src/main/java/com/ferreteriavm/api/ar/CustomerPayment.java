package com.ferreteriavm.api.ar;

import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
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
@Table(name = "customer_payments")
public class CustomerPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "accounts_receivable_id", nullable = false)
    private AccountReceivable accountReceivable;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "payment_method_id", nullable = false)
    private PaymentMethod paymentMethod;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exchange_rate_id", nullable = false)
    private ExchangeRate exchangeRate;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 14, scale = 4)
    private BigDecimal amount;

    @Column(name = "exchange_rate_value", nullable = false, precision = 14, scale = 4)
    private BigDecimal exchangeRateValue;

    @Column(name = "amount_reference_usd", nullable = false, precision = 14, scale = 4)
    private BigDecimal amountReferenceUsd;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    @Column(length = 120)
    private String reference;

    protected CustomerPayment() {}

    public CustomerPayment(
            AccountReceivable accountReceivable,
            PaymentMethod paymentMethod,
            ExchangeRate exchangeRate,
            User user,
            String currency,
            BigDecimal amount,
            BigDecimal exchangeRateValue,
            BigDecimal amountReferenceUsd,
            Instant paidAt,
            String reference) {
        this.accountReceivable = accountReceivable;
        this.paymentMethod = paymentMethod;
        this.exchangeRate = exchangeRate;
        this.user = user;
        this.currency = currency;
        this.amount = amount;
        this.exchangeRateValue = exchangeRateValue;
        this.amountReferenceUsd = amountReferenceUsd;
        this.paidAt = paidAt;
        this.reference = reference;
    }

    public Long getId() {
        return id;
    }

    public AccountReceivable getAccountReceivable() {
        return accountReceivable;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public ExchangeRate getExchangeRate() {
        return exchangeRate;
    }

    public User getUser() {
        return user;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getExchangeRateValue() {
        return exchangeRateValue;
    }

    public BigDecimal getAmountReferenceUsd() {
        return amountReferenceUsd;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public String getReference() {
        return reference;
    }
}
