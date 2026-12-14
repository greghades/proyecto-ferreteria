-- Slice 9 (09-unidades-decimales-estrictos): Normalización de unidades y congruencia estricta de decimales

-- 1. Corregir Galón (GAL) para que solo admita cantidades enteras
UPDATE units
SET allows_fraction = FALSE
WHERE LOWER(name) IN ('galón', 'galon')
   OR UPPER(abbreviation) = 'GAL';

-- 2. Insertar de forma idempotente las unidades estándar faltantes (PostgreSQL 16 + H2 MODE=PostgreSQL)
INSERT INTO units (name, abbreviation, allows_fraction)
SELECT 'Litro', 'L', TRUE
WHERE NOT EXISTS (
    SELECT 1 FROM units WHERE LOWER(name) = 'litro' OR UPPER(abbreviation) = 'L'
);

INSERT INTO units (name, abbreviation, allows_fraction)
SELECT 'Cuarto', '1/4 GAL', FALSE
WHERE NOT EXISTS (
    SELECT 1 FROM units WHERE LOWER(name) = 'cuarto' OR UPPER(abbreviation) = '1/4 GAL'
);

INSERT INTO units (name, abbreviation, allows_fraction)
SELECT 'Cuñete', 'CUN', FALSE
WHERE NOT EXISTS (
    SELECT 1 FROM units WHERE LOWER(name) IN ('cuñete', 'cunete') OR UPPER(abbreviation) = 'CUN'
);

INSERT INTO units (name, abbreviation, allows_fraction)
SELECT 'Saco', 'SAC', FALSE
WHERE NOT EXISTS (
    SELECT 1 FROM units WHERE LOWER(name) = 'saco' OR UPPER(abbreviation) = 'SAC'
);

INSERT INTO units (name, abbreviation, allows_fraction)
SELECT 'Par', 'PAR', FALSE
WHERE NOT EXISTS (
    SELECT 1 FROM units WHERE LOWER(name) = 'par' OR UPPER(abbreviation) = 'PAR'
);

-- 3. Sincronizar presentaciones existentes cuya unidad no permite decimales
UPDATE product_units
SET allows_fraction = FALSE
WHERE unit_id IN (
    SELECT id FROM units WHERE allows_fraction = FALSE
);
