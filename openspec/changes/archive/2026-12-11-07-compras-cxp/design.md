# Diseño Técnico: 07-compras-cxp

## 1. Contexto y Alcance
Implementa el **Slice 7 (`07-compras-cxp`)** como módulo exclusivo del rol `ADMIN`, integrándose con:
- `InventoryService.applyMovement(...)` (`MovementType.ENTRY` con `MovementReferenceType.PURCHASE` al confirmar; `MovementType.EXIT` con `MovementReferenceType.CANCELLATION` al anular).
- `ProductRepository`, `ProductUnitRepository`, `ExchangeRateRepository`, `PaymentMethodRepository` y `AuditService`.
- Frontend `/compras` (actualmente mockeado con `useStore()` en `frontend/src/routes/compras.tsx`).

## 2. Decisiones de Diseño Clave

### 2.1 Esquema de Base de Datos (`V7__init_suppliers_purchases_and_ap.sql`)
- **`suppliers`**:
  - `id BIGSERIAL PRIMARY KEY`
  - `name VARCHAR(160) NOT NULL`
  - `document_id VARCHAR(32) NULL` *(RIF / Cédula)*
  - `contact_name VARCHAR(120) NULL`
  - `phone VARCHAR(40) NULL`
  - `email VARCHAR(120) NULL`
  - `address VARCHAR(300) NULL`
  - `notes VARCHAR(500) NULL`
  - `is_active BOOLEAN NOT NULL DEFAULT TRUE`
  - `created_at`, `updated_at` (`TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`)
- **`purchases`**:
  - `id BIGSERIAL PRIMARY KEY`
  - `purchase_number VARCHAR(32) NOT NULL UNIQUE` *(autogenerado `CMP-000001` vía `purchase_number_seq`)*
  - `supplier_id BIGINT NOT NULL REFERENCES suppliers (id)`
  - `created_by_user_id BIGINT NOT NULL REFERENCES users (id)`
  - `confirmed_by_user_id BIGINT NULL REFERENCES users (id)`
  - `exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id)`
  - `purchase_date DATE NOT NULL`
  - `registered_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `supplier_reference VARCHAR(120) NULL` *(N° factura o nota de entrega del proveedor)*
  - `currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES'))`
  - `exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0)`
  - `exchange_rate_source VARCHAR(16) NOT NULL`
  - `total_original_amount NUMERIC(14, 4) NOT NULL CHECK (total_original_amount > 0)`
  - `total_amount_usd NUMERIC(14, 4) NOT NULL CHECK (total_amount_usd > 0)`
  - `payment_condition VARCHAR(16) NOT NULL CHECK (payment_condition IN ('CASH', 'CREDIT'))`
  - `purchase_status VARCHAR(16) NOT NULL CHECK (purchase_status IN ('DRAFT', 'CONFIRMED', 'CANCELLED'))`
  - `update_catalog_cost BOOLEAN NOT NULL DEFAULT FALSE`
  - `due_date DATE NULL`
  - `confirmed_at TIMESTAMP WITH TIME ZONE NULL`
  - `cancelled_at TIMESTAMP WITH TIME ZONE NULL`
  - `cancellation_reason VARCHAR(500) NULL`
  - `notes VARCHAR(500) NULL`
- **`purchase_items`**:
  - `id BIGSERIAL PRIMARY KEY`
  - `purchase_id BIGINT NOT NULL REFERENCES purchases (id)`
  - `product_id BIGINT NOT NULL REFERENCES products (id)`
  - `product_unit_id BIGINT NULL REFERENCES product_units (id)`
  - `quantity_entered NUMERIC(14, 4) NOT NULL CHECK (quantity_entered > 0)`
  - `conversion_factor_snapshot NUMERIC(14, 4) NOT NULL CHECK (conversion_factor_snapshot > 0)`
  - `quantity_base NUMERIC(14, 4) NOT NULL CHECK (quantity_base > 0)`
  - `unit_cost NUMERIC(14, 4) NOT NULL CHECK (unit_cost > 0)` *(en la moneda de la compra)*
  - `unit_cost_base_usd NUMERIC(16, 6) NOT NULL CHECK (unit_cost_base_usd > 0)` *(costo unitario por unidad base en USD, 6 decimales)*
  - `line_total NUMERIC(14, 4) NOT NULL CHECK (line_total > 0)` *(en la moneda de la compra)*
- **`accounts_payable`**:
  - `id BIGSERIAL PRIMARY KEY`
  - `purchase_id BIGINT NOT NULL UNIQUE REFERENCES purchases (id)`
  - `supplier_id BIGINT NOT NULL REFERENCES suppliers (id)`
  - `currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES'))`
  - `original_amount NUMERIC(14, 4) NOT NULL CHECK (original_amount > 0)`
  - `outstanding_amount NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount >= 0 AND outstanding_amount <= original_amount)`
  - `original_amount_usd NUMERIC(14, 4) NOT NULL CHECK (original_amount_usd > 0)`
  - `outstanding_amount_usd NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount_usd >= 0)`
  - `due_date DATE NULL`
  - `status VARCHAR(20) NOT NULL CHECK (status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED'))`
  - `created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
- **`supplier_payments`**:
  - `id BIGSERIAL PRIMARY KEY`
  - `accounts_payable_id BIGINT NOT NULL REFERENCES accounts_payable (id)`
  - `payment_method_id BIGINT NOT NULL REFERENCES payment_methods (id)`
  - `exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id)`
  - `user_id BIGINT NOT NULL REFERENCES users (id)`
  - `currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES'))`
  - `amount NUMERIC(14, 4) NOT NULL CHECK (amount > 0)`
  - `exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0)`
  - `amount_reference_usd NUMERIC(14, 4) NOT NULL CHECK (amount_reference_usd > 0)`
  - `paid_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `reference VARCHAR(120) NULL`

### 2.2 Reglas de Negocio y Precisión (`BigDecimal`)
1. **Cálculo de costos en `purchase_items`:**
   - Si `productUnitId != null`: validar que pertenezca al producto y que `productUnit.isCanPurchase()` sea `true`; validar `allowsFraction` antes de aceptar decimales.
   - `quantityBase = quantityEntered * conversionFactor` (escala 4, `HALF_UP`).
   - `unitCostUsd = (currency == USD) ? unitCost : unitCost / exchangeRateValue` (escala 6, `HALF_UP`).
   - `unitCostBaseUsd = unitCostUsd / conversionFactor` (escala 6, `HALF_UP`).
   - `lineTotal = unitCost * quantityEntered` (escala 4, `HALF_UP`).
   - `totalOriginalAmount = sum(lineTotal)`; `totalAmountUsd = (currency == USD) ? totalOriginalAmount : totalOriginalAmount / exchangeRateValue` (escala 4, `HALF_UP`).
2. **Confirmación de Compra (`DRAFT` → `CONFIRMED`):**
   - Solo compras en estado `DRAFT` pueden confirmarse.
   - Por cada ítem: `inventoryService.applyMovement(product, user, MovementType.ENTRY, MovementReferenceType.PURCHASE, purchase.getId(), item.getQuantityBase(), "Compra " + purchaseNumber)`.
   - Si `purchase.isUpdateCatalogCost()`: actualizar `product.referenceUnitCostBaseUsd = item.getUnitCostBaseUsd()` y recalcular `salePrice = unitCostBaseUsd * (1 + markupPct / 100)` (escala 4, `HALF_UP`), manteniendo `offerPriceUsd` solo si sigue siendo `< salePrice` (o limpiándolo/advirtiendo si quedara `>= salePrice`), y registrar auditoría.
   - Crear `AccountPayable` (`originalAmount = totalOriginalAmount`, `originalAmountUsd = totalAmountUsd`, `dueDate = purchase.dueDate`):
     - Si `paymentCondition == CASH` y el request de confirmación incluye `paymentMethodId`: validar que `pm.currency == purchase.currency`, crear `SupplierPayment` por `totalOriginalAmount` y marcar `AccountPayable` como `PAID` (`outstandingAmount = 0`).
     - En caso contrario (`CREDIT` o `CASH` sin método inmediato): `AccountPayable` queda en `UNPAID`.
3. **Anulación de Compra (`CANCELLED`):**
   - Motivo `reason` obligatorio.
   - Si `DRAFT`: cambia a `CANCELLED` sin tocar stock ni CxP.
   - Si `CONFIRMED`:
     - Si `AccountPayable` tiene pagos registrados en `supplier_payments` y `paymentCondition == CREDIT` (o `status == PARTIALLY_PAID` / `PAID` con pagos): bloquear con `BusinessException("No se puede anular una compra que ya tiene pagos registrados en Cuentas por Pagar")`.
     - Por cada ítem: `inventoryService.applyMovement(product, user, MovementType.EXIT, MovementReferenceType.CANCELLATION, purchase.getId(), item.getQuantityBase().negate(), "Anulación compra " + purchaseNumber + ": " + reason)`. Si el stock actual es insuficiente, `InventoryService` lanza `BusinessException` y la transacción hace rollback garantizando cero stock negativo.
     - Marcar `AccountPayable` como `CANCELLED` (`outstanding = 0`).
4. **Cuentas por Pagar y Alertas de Vencimiento:**
   - `overdue = isOpen && dueDate != null && dueDate.isBefore(today)`
   - `dueSoon = isOpen && dueDate != null && !dueDate.isBefore(today) && !dueDate.isAfter(today.plusDays(7))`
   - Abonos (`POST /api/accounts-payable/{id}/payments`): moneda estrictamente igual a `ap.currency`, `0 < amount <= ap.outstandingAmount`, actualiza `PARTIALLY_PAID` / `PAID` y audita en `audit_logs` sin tocar inventario.

### 2.3 Seguridad / RBAC (`SecurityConfig`)
Añadir en `SecurityConfig`:
- `.requestMatchers("/api/suppliers/**").hasRole("ADMIN")`
- `.requestMatchers("/api/purchases/**").hasRole("ADMIN")`
- `.requestMatchers("/api/accounts-payable/**").hasRole("ADMIN")`
Cualquier solicitud de `OPERATOR` a estos endpoints responde `403 Forbidden`.

### 2.4 Arquitectura Frontend (`/compras` y `/`)
- **`frontend/src/routes/compras.tsx`** (bajo `<AdminOnly>`):
  - Tres pestañas claras: **Compras** (formulario de nueva compra con guardar borrador / confirmar de una vez + tabla de compras con acciones Confirmar borrador / Ver detalle / Anular), **Cuentas por Pagar** (tarjetas KPI + alerta destacada de cuentas vencidas y próximas a vencer en 7 días, filtros por estado/moneda/vencimiento y modal de detalle + abono filtrado a la moneda de la deuda) y **Proveedores** (buscador, crear/editar y activar/desactivar).
- **`frontend/src/routes/index.tsx`**:
  - Agregar tarjeta/indicador compacto para `ADMIN` mostrando cuántas CxP están vencidas o próximas a vencer con enlace directo a `/compras`.
