-- Slice 4 (04-importacion-excel): Trazabilidad de lotes y filas de importación masiva desde Excel/CSV

CREATE TABLE import_batches (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id),
    file_name VARCHAR(255) NOT NULL,
    sheet_name VARCHAR(120) NULL,
    total_rows INTEGER NOT NULL CHECK (total_rows >= 0),
    imported_count INTEGER NOT NULL CHECK (imported_count >= 0),
    price_pending_count INTEGER NOT NULL CHECK (price_pending_count >= 0),
    skipped_duplicate_count INTEGER NOT NULL CHECK (skipped_duplicate_count >= 0),
    error_count INTEGER NOT NULL CHECK (error_count >= 0),
    categories_created_count INTEGER NOT NULL DEFAULT 0 CHECK (categories_created_count >= 0),
    imported_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_import_batches_imported_at
    ON import_batches (imported_at DESC, id DESC);

CREATE TABLE import_batch_items (
    id BIGSERIAL PRIMARY KEY,
    batch_id BIGINT NOT NULL REFERENCES import_batches (id),
    row_number INTEGER NOT NULL CHECK (row_number >= 1),
    status VARCHAR(30) NOT NULL CHECK (status IN ('IMPORTED', 'SKIPPED_DUPLICATE', 'ERROR')),
    raw_code VARCHAR(64) NULL,
    resolved_code VARCHAR(64) NULL,
    product_id BIGINT NULL REFERENCES products (id),
    product_name VARCHAR(200) NULL,
    category_name VARCHAR(100) NULL,
    base_unit_abbreviation VARCHAR(16) NULL,
    initial_stock NUMERIC(14, 4) NOT NULL DEFAULT 0.0000 CHECK (initial_stock >= 0),
    price_pending BOOLEAN NOT NULL DEFAULT FALSE,
    detail_message VARCHAR(500) NULL
);

CREATE INDEX idx_import_batch_items_batch_row
    ON import_batch_items (batch_id, row_number ASC);
