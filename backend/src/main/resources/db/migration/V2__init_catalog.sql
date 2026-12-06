-- Slice 2 (02-catalogo-buscador): Maestros de Catálogo, Productos, Precios y Presentaciones

CREATE TABLE categories (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255) NULL
);

CREATE TABLE units (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(64) NOT NULL UNIQUE,
    abbreviation VARCHAR(16) NOT NULL,
    allows_fraction BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE SEQUENCE product_internal_code_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE products (
    id BIGSERIAL PRIMARY KEY,
    category_id BIGINT NOT NULL REFERENCES categories (id),
    base_unit_id BIGINT NOT NULL REFERENCES units (id),
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    reference_unit_cost_base_usd NUMERIC(16, 6) NOT NULL DEFAULT 0.000000 CHECK (reference_unit_cost_base_usd >= 0),
    markup_pct NUMERIC(8, 4) NOT NULL DEFAULT 40.0000 CHECK (markup_pct >= 0),
    sale_price NUMERIC(14, 4) NOT NULL DEFAULT 0.0000 CHECK (sale_price >= 0),
    offer_price_usd NUMERIC(14, 4) NULL CHECK (offer_price_usd IS NULL OR offer_price_usd > 0),
    minimum_stock NUMERIC(14, 4) NOT NULL DEFAULT 0.0000 CHECK (minimum_stock >= 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_products_name ON products (name);
CREATE INDEX idx_products_category_id ON products (category_id);

CREATE TABLE product_units (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT NOT NULL REFERENCES products (id),
    unit_id BIGINT NOT NULL REFERENCES units (id),
    conversion_factor_to_base NUMERIC(14, 4) NOT NULL CHECK (conversion_factor_to_base > 0),
    can_purchase BOOLEAN NOT NULL DEFAULT TRUE,
    can_sell BOOLEAN NOT NULL DEFAULT TRUE,
    allows_fraction BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_product_units_product_unit UNIQUE (product_id, unit_id)
);

CREATE INDEX idx_product_units_product_id ON product_units (product_id);

-- Seed inicial de categorías
INSERT INTO categories (name, description)
VALUES
    ('General', 'Categoría general por defecto'),
    ('Tornillería', 'Tornillos, tuercas, pernos, arandelas y fijaciones'),
    ('Material eléctrico', 'Cables, interruptores, tomacorrientes, breakers y bombillos'),
    ('Plomería', 'Tubos, conexiones, llaves y accesorios hidráulicos'),
    ('Herramientas', 'Herramientas manuales y eléctricas'),
    ('Pinturas', 'Pinturas, solventes, brochas y rodillos');

-- Seed inicial de unidades de medida
INSERT INTO units (name, abbreviation, allows_fraction)
VALUES
    ('Unidad', 'UND', FALSE),
    ('Metro', 'm', TRUE),
    ('Kilogramo', 'kg', TRUE),
    ('Caja', 'CAJ', FALSE),
    ('Paquete', 'PAQ', FALSE),
    ('Rollo', 'ROL', FALSE),
    ('Galón', 'GAL', TRUE);
