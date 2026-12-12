# Propuesta: 06-clientes-cxc (Clientes, Ventas a Crédito en Moneda Única y Cuentas por Cobrar)

## Por qué
Con el POS de contado (`05-pos-contado-caja`) ya operativo sobre PostgreSQL, el mostrador de **Ferretería V&M** necesita soportar ventas a crédito (`CREDIT`) para clientes frecuentes y llevar el control de **Cuentas por Cobrar (`x cobrar`)** sin mezclar monedas. Actualmente no existe la tabla `customers` (en `V5` solo se dejó `sales.customer_id BIGINT NULL`), el POS solo admite ventas `CASH`, no hay registro de `accounts_receivable` ni de abonos parciales/totales (`customer_payments`), y la aplicación carece de la ruta `/cobrar` en el menú lateral para gestionar clientes, saldos pendientes y cobranzas.

## Qué cambia
1. **Migración Flyway (`V6__init_customers_and_ar.sql`):**
   - Creación de `customers` (`id`, `name`, `document_id`, `phone`, `email`, `address`, `notes`, `is_active`, `created_at`, `updated_at`).
   - Enlace de FK `sales.customer_id -> customers(id)` y constraint `CHECK (payment_condition = 'CASH' OR customer_id IS NOT NULL)` para garantizar que toda venta `CREDIT` tenga cliente asignado.
   - Creación de `accounts_receivable` (`sale_id UNIQUE`, `customer_id`, `currency IN ('USD', 'VES')`, `original_amount`, `outstanding_amount`, `original_amount_usd`, `outstanding_amount_usd`, `due_date`, `status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')`, `created_at`) con `CHECK (original_amount > 0)` y `CHECK (outstanding_amount >= 0 AND outstanding_amount <= original_amount)`.
   - Creación de `customer_payments` (`accounts_receivable_id`, `payment_method_id`, `exchange_rate_id`, `user_id`, `currency IN ('USD', 'VES')`, `amount > 0`, `exchange_rate_value > 0`, `amount_reference_usd > 0`, `paid_at`, `reference`).
2. **Backend (`com.ferreteriavm.api.customer`, `com.ferreteriavm.api.ar`, `com.ferreteriavm.api.sales`):**
   - **CRUD Clientes (`/api/customers`):** Creación, edición, búsqueda (`q`) y activación/desactivación para `ADMIN` y `OPERATOR`, con auditoría en `audit_logs`.
   - **Ventas a crédito en POS (`POST /api/sales`):** Extender `CreateSaleRequest` con `paymentCondition` (`CASH` por defecto, o `CREDIT`), `customerId`, `currency` (obligatorio cuando `CREDIT`, solo `USD` o `VES`) y `dueDate` (opcional).
     - En `CREDIT`: exige `customerId` activo, prohíbe `MIXED` y prohíbe `sale_payments` iniciales en la misma operación; aplica `offer_price_usd` únicamente si `currency == USD` (en `VES` cobra precio regular convertido a tasa vigente); descuenta inventario atómicamente vía `InventoryService.applyMovement(..., EXIT, SALE, ...)` y crea el registro `accounts_receivable` en estado `UNPAID` con el monto original en la moneda elegida (`USD` o `VES`).
   - **Anulación de ventas con CxC (`POST /api/sales/{id}/cancel`):** Bloquear la anulación si la venta tiene `accounts_receivable` con abonos registrados (`customer_payments` existentes o `status = PARTIALLY_PAID`/`PAID`); si está `UNPAID` sin abonos, marcar tanto `sales` como `accounts_receivable` en `CANCELLED` y devolver el stock.
   - **Cuentas por Cobrar y Abonos (`/api/accounts-receivable`):**
     - `GET /api/accounts-receivable` (filtros: `q`, `customerId`, `status`, `currency`, `overdueOnly`) y `GET /api/accounts-receivable/{id}` (detalle con historial de `customer_payments` y `items` de la venta).
     - `POST /api/accounts-receivable/{id}/payments` (`ADMIN` y `OPERATOR`): valida que `paymentMethod.currency` coincida estrictamente con `accounts_receivable.currency` (moneda única), valida `0 < amount <= outstanding_amount`, actualiza `outstanding_amount` y `status` (`PARTIALLY_PAID` / `PAID`), guarda `exchange_rate_value` y `amount_reference_usd` históricos y registra auditoría.
   - **Resumen Diario de Caja (`GET /api/cash-summary`):** Incorporar los abonos `customer_payments` del día dentro del desglose cobrado por moneda y método de pago (manteniendo la separación informativa entre ventas POS y cobranzas CxC).
3. **Frontend (`frontend/src/routes/pos.tsx`, `frontend/src/routes/cobrar.tsx`, `frontend/src/components/app/AppShell.tsx`, `frontend/src/services/api.ts`):**
   - **Navegación (`AppShell.tsx`):** Agregar enlace `x cobrar` (`/cobrar`, visible para `ADMIN` y `OPERATOR`).
   - **POS (`/pos`):** Selector de condición de pago **Contado (`CASH`)** vs. **Crédito (`CREDIT`)**. Al elegir **Crédito**: exigir selección (o creación rápida) de cliente, mostrar selector estricto de moneda única (**100% USD** o **100% VES**, sin mezcla) y fecha de vencimiento opcional, aplicando `offer_price_usd` solo si la moneda del crédito es `USD`.
   - **Vista `/cobrar`:** Pestañas **Cuentas por Cobrar** (listado con filtros por estado/moneda/vencidas, badges de estado y vencimiento, modal de detalle + registro de abono con métodos filtrados estrictamente a la moneda de la deuda) y **Clientes** (buscador, alta y edición de clientes).

## Capacidades (Specs)

### New Capabilities
- `customers-management`: Registro, consulta, búsqueda y edición de clientes en mostrador (`ADMIN` y `OPERATOR`).
- `accounts-receivable`: Ventas a crédito en moneda única (`USD` o `VES`), generación de `accounts_receivable`, abonos parciales/totales (`customer_payments`) con bloqueo estricto de mezcla de monedas, control de vencimientos y bloqueo de anulación cuando existen abonos.
- `ui-customers-ar`: Modo Crédito en `/pos` con cliente y moneda única obligatoria, más pantalla `/cobrar` conectada a la API real.

### Modified Capabilities
- `cash-daily-summary`: Amplía el Resumen Diario de Caja para consolidar también los abonos de Cuentas por Cobrar (`customer_payments`) cobrados en la fecha por moneda y método de pago.

## Fuera de Alcance (estricto en este slice)
- **Pagos mixtos en Cuentas por Cobrar o distribución de un solo pago entre múltiples deudas:** Prohibido por `docs/context/01-reglas-negocio.md` §8.
- **Compras a proveedores y Cuentas por Pagar (`accounts_payable`):** Corresponden al Slice 7 (`07-compras-cxp`).
- **Presupuestos y Gastos Operativos:** Fuera de alcance del MVP.

## Impacto
- **Base de datos:** Nueva migración `backend/src/main/resources/db/migration/V6__init_customers_and_ar.sql`.
- **Backend:** Nuevos paquetes `com.ferreteriavm.api.customer` y `com.ferreteriavm.api.ar`, actualización de `SaleService`, `CreateSaleRequest`, `SaleDetailResponse`, `SaleSummaryResponse`, `CashSummaryService` y `AccountsReceivableIntegrationTest`.
- **Frontend:** Ampliación de `frontend/src/services/api.ts`, actualización de `frontend/src/components/app/AppShell.tsx` y `frontend/src/routes/pos.tsx`, nueva ruta `frontend/src/routes/cobrar.tsx`, y pruebas `frontend/src/test/cobrar.test.tsx` + ampliación de `frontend/src/test/pos.test.tsx`.
