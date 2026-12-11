-- Slice 5 (05-pos-contado-caja): Ventas POS de contado, pagos mixtos, anulaciones y resumen diario de caja

CREATE SEQUENCE sale_receipt_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE sales (
    id BIGSERIAL PRIMARY KEY,
    receipt_number VARCHAR(32) NOT NULL UNIQUE,
    customer_id BIGINT NULL,
    created_by_user_id BIGINT NOT NULL REFERENCES users (id),
    exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id),
    sale_date DATE NOT NULL,
    registered_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    currency VARCHAR(10) NOT NULL CHECK (currency IN ('USD', 'VES', 'MIXED')),
    exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0),
    total_original_amount NUMERIC(14, 4) NOT NULL CHECK (total_original_amount > 0),
    total_amount_usd NUMERIC(14, 4) NOT NULL CHECK (total_amount_usd > 0),
    payment_condition VARCHAR(16) NOT NULL CHECK (payment_condition IN ('CASH', 'CREDIT')),
    sale_status VARCHAR(16) NOT NULL CHECK (sale_status IN ('CONFIRMED', 'CANCELLED')),
    cancelled_at TIMESTAMP WITH TIME ZONE NULL,
    cancellation_reason VARCHAR(500) NULL,
    CONSTRAINT chk_sales_credit_single_currency CHECK (payment_condition = 'CASH' OR currency <> 'MIXED')
);

CREATE TABLE sale_items (
    id BIGSERIAL PRIMARY KEY,
    sale_id BIGINT NOT NULL REFERENCES sales (id),
    product_id BIGINT NOT NULL REFERENCES products (id),
    product_unit_id BIGINT NULL REFERENCES product_units (id),
    authorized_by_user_id BIGINT NULL REFERENCES users (id),
    quantity_entered NUMERIC(14, 4) NOT NULL CHECK (quantity_entered > 0),
    conversion_factor_snapshot NUMERIC(14, 4) NOT NULL CHECK (conversion_factor_snapshot > 0),
    quantity_base NUMERIC(14, 4) NOT NULL CHECK (quantity_base > 0),
    catalog_unit_price NUMERIC(14, 4) NOT NULL CHECK (catalog_unit_price > 0),
    negotiated_unit_price NUMERIC(14, 4) NULL CHECK (negotiated_unit_price IS NULL OR negotiated_unit_price > 0),
    historical_unit_cost_base_usd NUMERIC(16, 6) NOT NULL CHECK (historical_unit_cost_base_usd >= 0),
    effective_markup_pct NUMERIC(8, 4) NULL,
    line_total NUMERIC(14, 4) NOT NULL CHECK (line_total > 0)
);

CREATE TABLE sale_payments (
    id BIGSERIAL PRIMARY KEY,
    sale_id BIGINT NOT NULL REFERENCES sales (id),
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

CREATE INDEX idx_sales_date_status
    ON sales (sale_date DESC, sale_status, id DESC);

CREATE INDEX idx_sale_items_sale
    ON sale_items (sale_id);

CREATE INDEX idx_sale_payments_sale
    ON sale_payments (sale_id);

CREATE INDEX idx_sale_payments_method_paid
    ON sale_payments (payment_method_id, paid_at DESC);
