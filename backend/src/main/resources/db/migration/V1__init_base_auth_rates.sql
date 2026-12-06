-- Slice 1 (01-base-auth-tasas): Seguridad, Configuración, Auditoría y Tasas USD/VES

CREATE TABLE roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(32) NOT NULL UNIQUE
);

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    role_id BIGINT NOT NULL REFERENCES roles (id),
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE exchange_rates (
    id BIGSERIAL PRIMARY KEY,
    reference_date DATE NOT NULL,
    source VARCHAR(16) NOT NULL CHECK (source IN ('BCV', 'MANUAL')),
    rate_ves_per_usd NUMERIC(14, 4) NOT NULL CHECK (rate_ves_per_usd > 0),
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by_user_id BIGINT NULL REFERENCES users (id)
);

CREATE INDEX idx_exchange_rates_recorded_at
    ON exchange_rates (recorded_at DESC, id DESC);

CREATE TABLE payment_methods (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(64) NOT NULL UNIQUE,
    currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES')),
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE audit_logs (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NULL REFERENCES users (id),
    entity_type VARCHAR(64) NOT NULL,
    entity_id BIGINT NULL,
    action VARCHAR(64) NOT NULL,
    old_values TEXT NULL,
    new_values TEXT NULL,
    reason TEXT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_logs_entity
    ON audit_logs (entity_type, entity_id, created_at DESC);

CREATE TABLE system_settings (
    id BIGSERIAL PRIMARY KEY,
    setting_key VARCHAR(100) NOT NULL UNIQUE,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Seed inicial de roles
INSERT INTO roles (name) VALUES ('ADMIN'), ('OPERATOR');

-- Seed inicial de usuarios de prueba (Admin123* / Operador123*)
INSERT INTO users (role_id, username, password_hash, full_name, is_active)
VALUES
    (
        (SELECT id FROM roles WHERE name = 'ADMIN'),
        'admin',
        '$2a$10$9HU6MvNJmEiaDixKqDd75uyFRt9ArguE/YZemSxRI9aeDVQZqbrFu',
        'Administrador V&M',
        TRUE
    ),
    (
        (SELECT id FROM roles WHERE name = 'OPERATOR'),
        'operador',
        '$2a$10$Kx1yzk2dPcC3l7M6pFGfCufKlXNWu0H9dEyBI8TFgOOEef.8lB9Me',
        'Operador Mostrador',
        TRUE
    );

-- Seed inicial de los 6 métodos de pago oficiales
INSERT INTO payment_methods (name, currency, is_active)
VALUES
    ('Zelle', 'USD', TRUE),
    ('Binance', 'USD', TRUE),
    ('Efectivo USD', 'USD', TRUE),
    ('Punto de Venta', 'VES', TRUE),
    ('Transferencia VES', 'VES', TRUE),
    ('Efectivo VES', 'VES', TRUE);

-- Tasa base inicial de respaldo para operación 100% offline desde el primer arranque
INSERT INTO exchange_rates (reference_date, source, rate_ves_per_usd, created_by_user_id)
VALUES (
    CURRENT_DATE,
    'MANUAL',
    60.0000,
    (SELECT id FROM users WHERE username = 'admin')
);

-- Configuración inicial del sistema
INSERT INTO system_settings (setting_key, setting_value)
VALUES
    ('company_name', 'Ferretería V&M'),
    ('company_slogan', 'Construimos tus sueños');
