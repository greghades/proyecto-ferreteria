-- Slice 7 (07-compras-cxp): Proveedores, Compras con Entrada a Inventario y Cuentas por Pagar (CxP)

CREATE SEQUENCE purchase_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE suppliers (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    document_id VARCHAR(32) NULL,
    contact_name VARCHAR(120) NULL,
    phone VARCHAR(40) NULL,
    email VARCHAR(120) NULL,
    address VARCHAR(300) NULL,
    notes VARCHAR(500) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_suppliers_name ON suppliers (name);

CREATE TABLE purchases (
    id BIGSERIAL PRIMARY KEY,
    purchase_number VARCHAR(32) NOT NULL UNIQUE,
    supplier_id BIGINT NOT NULL REFERENCES suppliers (id),
    created_by_user_id BIGINT NOT NULL REFERENCES users (id),
    confirmed_by_user_id BIGINT NULL REFERENCES users (id),
    exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id),
    purchase_date DATE NOT NULL,
    registered_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    supplier_reference VARCHAR(120) NULL,
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES')),
    exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0),
    exchange_rate_source VARCHAR(16) NOT NULL,
    total_original_amount NUMERIC(14, 4) NOT NULL CHECK (total_original_amount > 0),
    total_amount_usd NUMERIC(14, 4) NOT NULL CHECK (total_amount_usd > 0),
    payment_condition VARCHAR(16) NOT NULL CHECK (payment_condition IN ('CASH', 'CREDIT')),
    purchase_status VARCHAR(16) NOT NULL CHECK (purchase_status IN ('DRAFT', 'CONFIRMED', 'CANCELLED')),
    update_catalog_cost BOOLEAN NOT NULL DEFAULT FALSE,
    due_date DATE NULL,
    confirmed_at TIMESTAMP WITH TIME ZONE NULL,
    cancelled_at TIMESTAMP WITH TIME ZONE NULL,
    cancellation_reason VARCHAR(500) NULL,
    notes VARCHAR(500) NULL
);

CREATE INDEX idx_purchases_supplier ON purchases (supplier_id, purchase_date DESC);
CREATE INDEX idx_purchases_status ON purchases (purchase_status, registered_at DESC);

CREATE TABLE purchase_items (
    id BIGSERIAL PRIMARY KEY,
    purchase_id BIGINT NOT NULL REFERENCES purchases (id),
    product_id BIGINT NOT NULL REFERENCES products (id),
    product_unit_id BIGINT NULL REFERENCES product_units (id),
    quantity_entered NUMERIC(14, 4) NOT NULL CHECK (quantity_entered > 0),
    conversion_factor_snapshot NUMERIC(14, 4) NOT NULL CHECK (conversion_factor_snapshot > 0),
    quantity_base NUMERIC(14, 4) NOT NULL CHECK (quantity_base > 0),
    unit_cost NUMERIC(14, 4) NOT NULL CHECK (unit_cost > 0),
    unit_cost_base_usd NUMERIC(16, 6) NOT NULL CHECK (unit_cost_base_usd > 0),
    line_total NUMERIC(14, 4) NOT NULL CHECK (line_total > 0)
);

CREATE INDEX idx_purchase_items_purchase ON purchase_items (purchase_id);

CREATE TABLE accounts_payable (
    id BIGSERIAL PRIMARY KEY,
    purchase_id BIGINT NOT NULL UNIQUE REFERENCES purchases (id),
    supplier_id BIGINT NOT NULL REFERENCES suppliers (id),
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES')),
    original_amount NUMERIC(14, 4) NOT NULL CHECK (original_amount > 0),
    outstanding_amount NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount >= 0 AND outstanding_amount <= original_amount),
    original_amount_usd NUMERIC(14, 4) NOT NULL CHECK (original_amount_usd > 0),
    outstanding_amount_usd NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount_usd >= 0),
    due_date DATE NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ap_supplier_status ON accounts_payable (supplier_id, status);
CREATE INDEX idx_ap_status_due_date ON accounts_payable (status, due_date);

CREATE TABLE supplier_payments (
    id BIGSERIAL PRIMARY KEY,
    accounts_payable_id BIGINT NOT NULL REFERENCES accounts_payable (id),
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

CREATE INDEX idx_supplier_payments_ap ON supplier_payments (accounts_payable_id, paid_at DESC);
CREATE INDEX idx_supplier_payments_paid_at ON supplier_payments (paid_at DESC);
