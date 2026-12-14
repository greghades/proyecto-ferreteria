# Propuesta: 07-compras-cxp (Proveedores, Compras con Entrada a Inventario y Cuentas por Pagar)

## Por qué
Actualmente el sistema cubre catálogo, inventario, importación Excel, POS de contado, Resumen Diario de Caja y Clientes/Cuentas por Cobrar (`01` a `06`), pero la pantalla `/compras` sigue usando estado simulado (`useStore`) sin persistencia en PostgreSQL. Para completar el último vertical slice del MVP (`07-compras-cxp`), el `ADMIN` necesita gestionar **Proveedores**, registrar **Compras** de contado o a crédito (`DRAFT` → `CONFIRMED` → `CANCELLED`) con entrada automática a inventario (`inventory_movements`), opcionalmente actualizar el costo de referencia del catálogo, controlar **Cuentas por Pagar (`accounts_payable`)** con abonos parciales/totales (`supplier_payments`) y visualizar **alertas de vencimiento** (vencidas y próximas a vencer).

## Qué cambia
1. **Migración Flyway (`V7__init_suppliers_purchases_and_ap.sql`):**
   - Tabla `suppliers` (`id`, `name`, `document_id`, `contact_name`, `phone`, `email`, `address`, `notes`, `is_active`, `created_at`, `updated_at`).
   - Tabla `purchases` (`id`, `purchase_number` `UNIQUE`, `supplier_id`, `created_by_user_id`, `confirmed_by_user_id`, `exchange_rate_id`, `purchase_date`, `registered_at`, `supplier_reference`, `currency` `IN ('USD', 'VES')`, `exchange_rate_value`, `exchange_rate_source`, `total_original_amount`, `total_amount_usd`, `payment_condition` `IN ('CASH', 'CREDIT')`, `purchase_status` `IN ('DRAFT', 'CONFIRMED', 'CANCELLED')`, `update_catalog_cost`, `due_date`, `confirmed_at`, `cancelled_at`, `cancellation_reason`, `notes`).
   - Tabla `purchase_items` (`id`, `purchase_id`, `product_id`, `product_unit_id`, `quantity_entered`, `conversion_factor_snapshot`, `quantity_base`, `unit_cost`, `unit_cost_base_usd` `NUMERIC(16,6)`, `line_total`).
   - Tabla `accounts_payable` (`id`, `purchase_id` `UNIQUE`, `supplier_id`, `currency` `IN ('USD', 'VES')`, `original_amount`, `outstanding_amount`, `original_amount_usd`, `outstanding_amount_usd`, `due_date`, `status` `IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')`, `created_at`).
   - Tabla `supplier_payments` (`id`, `accounts_payable_id`, `payment_method_id`, `exchange_rate_id`, `user_id`, `currency` `IN ('USD', 'VES')`, `amount`, `exchange_rate_value`, `amount_reference_usd`, `paid_at`, `reference`).
2. **Backend (EXCLUSIVO `ADMIN` en `SecurityConfig`):**
   - **Proveedores (`com.ferreteriavm.api.supplier`):** `GET /api/suppliers`, `POST /api/suppliers`, `PUT /api/suppliers/{id}`, `PATCH /api/suppliers/{id}/status` con auditoría en `audit_logs`.
   - **Compras (`com.ferreteriavm.api.purchase`):**
     - `POST /api/purchases` (crea compra en estado `DRAFT` o la confirma inmediatamente si `confirmImmediately = true`), `PUT /api/purchases/{id}` (solo en `DRAFT`), `GET /api/purchases` (filtros: `supplierId`, `status`, `q`), `GET /api/purchases/{id}`.
     - `POST /api/purchases/{id}/confirm`: transiciona `DRAFT` → `CONFIRMED`, registra `ENTRY` en `inventory_movements` (`MovementReferenceType.PURCHASE`) por cada ítem, opcionalmente actualiza `products.reference_unit_cost_base_usd` (6 decimales) y recalcula `sale_price` según `markup_pct`, y genera `accounts_payable` (`UNPAID` para crédito o `PAID` + `supplier_payment` si contado con método de pago).
     - `POST /api/purchases/{id}/cancel`: anula `DRAFT` (sin tocar stock) o `CONFIRMED` (requiere motivo obligatorio, bloquea si la CxP ya tiene abonos en `supplier_payments`, revierte stock vía `EXIT` `CANCELLATION` respetando cero stock negativo, y marca `accounts_payable` en `CANCELLED`).
   - **Cuentas por Pagar (`com.ferreteriavm.api.ap`):**
     - `GET /api/accounts-payable` (filtros: `q`, `supplierId`, `status`, `currency`, `overdueOnly`, `dueSoonDays`) devolviendo banderas `overdue` y `dueSoon` (próxima a vencer en ≤ 7 días).
     - `GET /api/accounts-payable/{id}` (detalle con ítems de compra e historial de pagos).
     - `POST /api/accounts-payable/{id}/payments`: valida coincidencia estricta de moneda (`paymentMethod.currency == ap.currency`), `0 < amount <= outstandingAmount`, actualiza saldo y estado (`PARTIALLY_PAID` / `PAID`) sin alterar stock, y registra auditoría.
3. **Frontend (`frontend/src/routes/compras.tsx`, `frontend/src/services/api.ts`, `frontend/src/routes/index.tsx`):**
   - Reemplazar por completo `useStore()` en `/compras` por consultas y mutaciones reales contra `/api/suppliers`, `/api/purchases` y `/api/accounts-payable` (mantenido bajo `<AdminOnly>`).
   - Pestañas en `/compras`: **Nueva compra / Compras** (soporte de borrador `DRAFT`, confirmación inmediata o diferida, condición `CASH`/`CREDIT`, moneda `USD`/`VES`, fecha de vencimiento, actualización opcional de costos y anulación), **Cuentas por Pagar** (banner/KPIs de alertas vencidas y próximas a vencer, filtros, detalle y registro de abonos filtrados a la moneda de la deuda) y **Proveedores** (buscador, alta, edición y estado).
   - Mostrar KPI/alerta de **Cuentas por pagar vencidas / por vencer** en el Dashboard (`/` para `ADMIN`).

## Capacidades (Specs)

### New Capabilities
- `suppliers-management`: CRUD y activación/desactivación de proveedores exclusivo para `ADMIN`.
- `purchases-workflow`: Ciclo de vida de compras (`DRAFT` → `CONFIRMED` → `CANCELLED`), entrada automática a inventario (`PURCHASE`), actualización opcional de costo/precio de catálogo y reversión auditable.
- `accounts-payable`: Cuentas por Pagar en moneda única (`USD`/`VES`), abonos parciales/totales a proveedores (`supplier_payments`) y alertas de vencimiento (`overdue` y `dueSoon`).
- `ui-purchases-ap`: Pantalla `/compras` conectada a la API real (Compras, Cuentas por Pagar con alertas de vencimiento y Proveedores) exclusiva para `ADMIN`.

## Fuera de Alcance (estricto en este slice)
- Acceso de `OPERATOR` a proveedores, compras o CxP (estrictamente prohibido por `docs/context/01-reglas-negocio.md` §1).
- Gastos operativos, contabilidad general o retenciones fiscales SENIAT.
- Distribución de un solo pago entre múltiples facturas de proveedor o mezcla de monedas en una misma CxP.

## Impacto
- **Base de datos:** Nueva migración `backend/src/main/resources/db/migration/V7__init_suppliers_purchases_and_ap.sql`.
- **Backend:** Nuevos paquetes `com.ferreteriavm.api.supplier`, `com.ferreteriavm.api.purchase` y `com.ferreteriavm.api.ap`, reglas RBAC `hasRole("ADMIN")` en `SecurityConfig`, y `PurchasesAndPayablesIntegrationTest`.
- **Frontend:** Ampliación de `frontend/src/services/api.ts`, reescritura de `frontend/src/routes/compras.tsx` sobre la API real, alerta resumida en `frontend/src/routes/index.tsx` y tests en `frontend/src/test/compras.test.tsx`.
