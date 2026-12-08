-- Slice 3 (03-inventario-movimientos): Existencias por producto y trazabilidad de movimientos (Kardex)

CREATE TABLE product_stock (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT NOT NULL UNIQUE REFERENCES products (id),
    quantity_base NUMERIC(14, 4) NOT NULL DEFAULT 0.0000 CHECK (quantity_base >= 0),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE inventory_movements (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT NOT NULL REFERENCES products (id),
    user_id BIGINT NOT NULL REFERENCES users (id),
    movement_type VARCHAR(20) NOT NULL CHECK (movement_type IN ('ENTRY', 'EXIT', 'ADJUSTMENT')),
    reference_type VARCHAR(20) NOT NULL CHECK (reference_type IN ('SALE', 'PURCHASE', 'EXCEL_IMPORT', 'MANUAL', 'CANCELLATION')),
    reference_id BIGINT NULL,
    quantity_base_signed NUMERIC(14, 4) NOT NULL CHECK (quantity_base_signed <> 0),
    quantity_before NUMERIC(14, 4) NOT NULL CHECK (quantity_before >= 0),
    quantity_after NUMERIC(14, 4) NOT NULL CHECK (quantity_after >= 0),
    reason VARCHAR(500) NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_inventory_movements_balance CHECK (quantity_before + quantity_base_signed = quantity_after)
);

CREATE INDEX idx_inventory_movements_product_occurred
    ON inventory_movements (product_id, occurred_at DESC, id DESC);

CREATE INDEX idx_inventory_movements_occurred
    ON inventory_movements (occurred_at DESC, id DESC);

-- Backfill inicial en 0.0000 para todos los productos existentes
INSERT INTO product_stock (product_id, quantity_base)
SELECT id, 0.0000
FROM products;
