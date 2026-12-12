-- Slice 6 (06-clientes-cxc): Clientes, ventas a crédito en moneda única y Cuentas por Cobrar (CxC)

CREATE TABLE customers (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    document_id VARCHAR(32) NULL,
    phone VARCHAR(40) NULL,
    email VARCHAR(120) NULL,
    address VARCHAR(300) NULL,
    notes VARCHAR(500) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_customers_name ON customers (name);

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_customer
    FOREIGN KEY (customer_id) REFERENCES customers (id);

ALTER TABLE sales
    ADD CONSTRAINT chk_sales_credit_requires_customer
    CHECK (payment_condition = 'CASH' OR customer_id IS NOT NULL);

CREATE INDEX idx_sales_customer ON sales (customer_id);

CREATE TABLE accounts_receivable (
    id BIGSERIAL PRIMARY KEY,
    sale_id BIGINT NOT NULL UNIQUE REFERENCES sales (id),
    customer_id BIGINT NOT NULL REFERENCES customers (id),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES')),
    original_amount NUMERIC(14, 4) NOT NULL CHECK (original_amount > 0),
    outstanding_amount NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount >= 0 AND outstanding_amount <= original_amount),
    original_amount_usd NUMERIC(14, 4) NOT NULL CHECK (original_amount_usd > 0),
    outstanding_amount_usd NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount_usd >= 0),
    due_date DATE NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ar_customer_status ON accounts_receivable (customer_id, status);
CREATE INDEX idx_ar_status_due_date ON accounts_receivable (status, due_date);

CREATE TABLE customer_payments (
    id BIGSERIAL PRIMARY KEY,
    accounts_receivable_id BIGINT NOT NULL REFERENCES accounts_receivable (id),
    payment_method_id BIGINT NOT NULL REFERENCES payment_methods (id),
    exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id),
    user_id BIGINT NOT NULL REFERENCES users (id),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES')),
    amount NUMERIC(14, 4) NOT NULL CHECK (amount > 0),
    exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0),
    amount_reference_usd NUMERIC(14, 4) NOT NULL CHECK (amount_reference_usd > 0),
    paid_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reference VARCHAR(120) NULL
);

CREATE INDEX idx_customer_payments_ar ON customer_payments (accounts_receivable_id, paid_at DESC);
CREATE INDEX idx_customer_payments_paid_at ON customer_payments (paid_at DESC);
