# 02 — Modelo de Datos PostgreSQL (MVP Enero)

## 1. Convenciones Obligatorias (Flyway + JPA)
- **Motor:** PostgreSQL local. Todas las tablas usan `id BIGSERIAL PRIMARY KEY`.
- **Precisión monetaria:** `NUMERIC(14,4)` para precios, totales, pagos, tasas y saldos.
- **Precisión de costo base:** `NUMERIC(16,6)` para `reference_unit_cost_base_usd` y `unit_cost_base_usd`.
- **Cantidades:** `NUMERIC(14,4)` para soportar fracciones (metros, kg) sin errores de coma flotante.
- **Integridad:** Prohibido usar `FLOAT`/`DOUBLE`. Todo cambio de stock ocurre vía `@Transactional` insertando en `inventory_movements` y actualizando `product_stock`.

## 2. Tablas por Módulo

### A. Seguridad, Configuración y Tasas
- **`roles`**: `id`, `name` (`UNIQUE`: `'ADMIN'`, `'OPERATOR'`).
- **`users`**: `id`, `role_id` (FK), `username` (`UNIQUE`), `password_hash`, `full_name`, `is_active`, `created_at`.
- **`exchange_rates`**: `id`, `reference_date`, `source` (`'BCV'` | `'MANUAL'`), `rate_ves_per_usd` `NUMERIC(14,4)`, `recorded_at`, `created_by_user_id` (FK nullable).
- **`payment_methods`**: `id`, `name` (`UNIQUE`), `currency` (`'USD'` | `'VES'`), `is_active`.
  - *Seed inicial:* `Zelle` (USD), `Binance` (USD), `Efectivo USD` (USD), `Punto de Venta` (VES), `Transferencia VES` (VES), `Efectivo VES` (VES).
- **`audit_logs`**: `id`, `user_id` (FK), `entity_type`, `entity_id`, `action`, `old_values` (`JSONB`/`TEXT`), `new_values` (`JSONB`/`TEXT`), `reason`, `created_at`.
- **`system_settings`**: `id`, `setting_key` (`UNIQUE`), `setting_value`, `updated_at`.

### B. Catálogo e Inventario
- **`categories`**: `id`, `name` (`UNIQUE`), `description`.
- **`units`**: `id`, `name` (`UNIQUE`), `abbreviation`, `allows_fraction` (`BOOLEAN`).
- **`products`**:
  - `id`, `category_id` (FK), `base_unit_id` (FK), `code` (`UNIQUE NOT NULL`), `name` (`NOT NULL`).
  - `reference_unit_cost_base_usd` `NUMERIC(16,6) DEFAULT 0`.
  - `markup_pct` `NUMERIC(8,4) DEFAULT 40.0000`.
  - `sale_price` `NUMERIC(14,4) DEFAULT 0` *(precio base USD a tasa BCV)*.
  - `offer_price_usd` `NUMERIC(14,4) NULL` *(precio especial opcional en divisas)*.
  - `minimum_stock` `NUMERIC(14,4) DEFAULT 0`, `is_active` (`BOOLEAN DEFAULT TRUE`).
- **`product_units`**: `id`, `product_id` (FK), `unit_id` (FK), `conversion_factor_to_base` `NUMERIC(14,4)`, `can_purchase`, `can_sell`, `allows_fraction`.
- **`product_stock`**: `id`, `product_id` (`FK UNIQUE`), `quantity_base` `NUMERIC(14,4) NOT NULL CHECK (quantity_base >= 0)`, `updated_at`.
- **`inventory_movements`**:
  - `id`, `product_id` (FK), `user_id` (FK), `movement_type` (`'ENTRY'` | `'EXIT'` | `'ADJUSTMENT'`).
  - `reference_type` (`'SALE'` | `'PURCHASE'` | `'EXCEL_IMPORT'` | `'MANUAL'` | `'CANCELLATION'`), `reference_id` (`BIGINT NULL`).
  - `quantity_base_signed`, `quantity_before`, `quantity_after` (`CHECK (quantity_after >= 0)`), `reason`, `occurred_at`.

### C. Ventas (POS) y Cuentas por Cobrar (CxC)
- **`customers`**: `id`, `name` (`NOT NULL`), `phone`, `email`, `address`, `notes`.
- **`sales`**:
  - `id`, `receipt_number` (`UNIQUE`), `customer_id` (`FK NULL`, obligatorio si es crédito), `created_by_user_id` (FK), `exchange_rate_id` (FK).
  - `sale_date`, `registered_at`, `currency` (`'USD'` | `'VES'` | `'MIXED'`; `'MIXED'` solo permitido si `payment_condition = 'CASH'`).
  - `exchange_rate_value` `NUMERIC(14,4)`, `total_original_amount` `NUMERIC(14,4)`, `total_amount_usd` `NUMERIC(14,4)`.
  - `payment_condition` (`'CASH'` | `'CREDIT'`), `sale_status` (`'CONFIRMED'` | `'CANCELLED'`), `cancelled_at`, `cancellation_reason`.
- **`sale_items`**:
  - `id`, `sale_id` (FK), `product_id` (FK), `product_unit_id` (`FK NULL`), `authorized_by_user_id` (`FK NULL`).
  - `quantity_entered`, `conversion_factor_snapshot`, `quantity_base`.
  - `catalog_unit_price`, `negotiated_unit_price` (`NULL` si no hubo negociación/descuento), `historical_unit_cost_base_usd` `NUMERIC(16,6)`, `effective_markup_pct`, `line_total`.
- **`sale_payments`** *(solo ventas de contado; soporta 1 o múltiples filas por venta para pagos mixtos)*:
  - `id`, `sale_id` (FK), `payment_method_id` (FK), `exchange_rate_id` (FK), `user_id` (FK).
  - `currency` (`'USD'` | `'VES'`), `amount` `NUMERIC(14,4)`, `exchange_rate_value` `NUMERIC(14,4)`, `amount_reference_usd` `NUMERIC(14,4)`, `paid_at`, `reference`.
- **`accounts_receivable`** *(solo ventas a crédito; moneda estrictamente única)*:
  - `id`, `sale_id` (`FK UNIQUE`), `currency` (`'USD'` | `'VES'`, **NO permite `'MIXED'`**), `original_amount_usd`, `outstanding_amount_usd`, `due_date`, `status` (`'UNPAID'` | `'PARTIALLY_PAID'` | `'PAID'` | `'CANCELLED'`), `created_at`.
- **`customer_payments`** *(abonos a CxC)*:
  - `id`, `accounts_receivable_id` (FK), `payment_method_id` (FK), `exchange_rate_id` (FK), `user_id` (FK).
  - `currency` *(debe coincidir con la moneda del crédito)*, `amount`, `exchange_rate_value`, `amount_reference_usd`, `paid_at`, `reference`.

### D. Compras y Cuentas por Pagar (CxP)
- **`suppliers`**: `id`, `name` (`NOT NULL`), `phone`, `email`, `address`, `notes`, `is_active`.
- **`purchases`**:
  - `id`, `supplier_id` (FK), `created_by_user_id` (FK), `confirmed_by_user_id` (FK), `exchange_rate_id` (FK).
  - `purchase_date`, `registered_at`, `supplier_reference`, `currency`, `exchange_rate_value`, `exchange_rate_source`.
  - `total_original_amount`, `total_amount_usd`, `payment_condition` (`'CASH'` | `'CREDIT'`), `purchase_status` (`'DRAFT'` | `'CONFIRMED'` | `'CANCELLED'`), `confirmed_at`, `cancelled_at`, `cancellation_reason`, `notes`.
- **`purchase_items`**:
  - `id`, `purchase_id` (FK), `product_id` (FK), `product_unit_id` (`FK NULL`).
  - `quantity_entered`, `conversion_factor_snapshot`, `quantity_base`, `unit_cost`, `unit_cost_base_usd` `NUMERIC(16,6)`, `line_total`.
- **`accounts_payable`**:
  - `id`, `purchase_id` (`FK UNIQUE`), `original_amount_usd`, `outstanding_amount_usd`, `due_date` *(usada para alertas de vencimiento)*, `status` (`'UNPAID'` | `'PARTIALLY_PAID'` | `'PAID'` | `'CANCELLED'`), `created_at`.
- **`supplier_payments`**:
  - `id`, `accounts_payable_id` (FK), `payment_method_id` (FK), `exchange_rate_id` (FK), `user_id` (FK).
  - `currency`, `amount`, `exchange_rate_value`, `amount_reference_usd`, `paid_at`, `reference`.

## 3. Reglas de Integridad Clave en BD
- `CHECK (quantity_base >= 0)` en `product_stock` (defensa en profundidad contra stock negativo).
- `UNIQUE (sale_id)` en `accounts_receivable` y `UNIQUE (purchase_id)` en `accounts_payable`.
- `INVENTORY_MOVEMENTS.reference_type + reference_id` es polimórfica: el servicio backend debe validar existencia antes de insertar.