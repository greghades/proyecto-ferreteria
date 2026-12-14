# Tareas de Implementación: 07-compras-cxp

> Orden obligatorio según `AGENTS.md`: **Migración Flyway → Backend + Tests → Conexión Frontend (`frontend/`)**.

## 1. Migración Flyway de Proveedores, Compras y Cuentas por Pagar

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V7__init_suppliers_purchases_and_ap.sql` con tablas `suppliers`, `purchases` (y secuencia `purchase_number_seq`), `purchase_items`, `accounts_payable` (`UNIQUE purchase_id`) y `supplier_payments`, incluyendo constraints `CHECK` y precisión `NUMERIC(14,4)` / `NUMERIC(16,6)` compatibles con PostgreSQL 16 y H2 (`MODE=PostgreSQL`).

## 2. Backend (Exclusivo ADMIN): Proveedores, Compras, Cuentas por Pagar y Tests

- [x] 2.1 Actualizar `SecurityConfig.java` restringiendo `/api/suppliers/**`, `/api/purchases/**` y `/api/accounts-payable/**` exclusivamente a `ADMIN`.
- [x] 2.2 Crear paquete `com.ferreteriavm.api.supplier` con `Supplier`, `SupplierRepository`, DTOs (`SupplierRequest`, `SupplierResponse`, `SupplierStatusRequest`), `SupplierService` (con auditoría) y `SupplierController` (`GET`, `POST`, `PUT`, `PATCH /status`).
- [x] 2.3 Crear paquete `com.ferreteriavm.api.ap` con `AccountPayableStatus`, `AccountPayable`, `SupplierPayment`, `AccountPayableRepository`, `SupplierPaymentRepository`, DTOs (`AccountPayableSummaryResponse`, `AccountPayableDetailResponse`, `SupplierPaymentResponse`, `RegisterSupplierPaymentRequest`), `AccountPayableService` (validación estricta de moneda única, abonos parciales/totales, banderas `overdue` y `dueSoon`) y `AccountPayableController`.
- [x] 2.4 Crear paquete `com.ferreteriavm.api.purchase` con enums (`PurchaseStatus`, `PurchaseCurrency`), entidades (`Purchase`, `PurchaseItem`), repositorios (`PurchaseRepository`), DTOs (`CreatePurchaseRequest`, `CreatePurchaseItemRequest`, `ConfirmPurchaseRequest`, `CancelPurchaseRequest`, `PurchaseSummaryResponse`, `PurchaseDetailResponse`, `PurchaseItemResponse`), `PurchaseService` (`DRAFT` → `CONFIRMED` → `CANCELLED`, entrada automática vía `InventoryService.applyMovement(..., ENTRY, PURCHASE, ...)`, actualización opcional de costo base 6 dec + precio según margen, creación de `AccountPayable`, y reversión/bloqueo en anulación) y `PurchaseController`.
- [ ] 2.5 Escribir `backend/src/test/java/com/ferreteriavm/api/PurchasesAndPayablesIntegrationTest.java` cubriendo: bloqueo `403 Forbidden` para `OPERATOR`, CRUD proveedores, compra `DRAFT` sin efecto en stock, confirmación con incremento de stock + actualización opcional de costo + creación de `AccountPayable`, abonos parciales/totales con bloqueo estricto de moneda mezclada, alertas `overdue` / `dueSoon`, y anulación (exitosa sin pagos restaurando stock y bloqueada con pagos o stock insuficiente).

## 3. Frontend: Pantalla `/compras` Real, Alertas CxP en Dashboard y Tests

- [x] 3.1 Ampliar `frontend/src/services/api.ts` con tipos y funciones para Proveedores (`fetchSuppliers`, `createSupplier`, `updateSupplier`, `updateSupplierStatus`), Compras (`fetchPurchases`, `fetchPurchaseDetail`, `createPurchase`, `updatePurchase`, `confirmPurchase`, `cancelPurchase`) y Cuentas por Pagar (`fetchAccountsPayable`, `fetchAccountPayableDetail`, `registerSupplierPayment`).
- [x] 3.2 Reescribir `frontend/src/routes/compras.tsx` (bajo `<AdminOnly>`) conectada a la API real (eliminando `useStore()`) con pestañas **Compras** (borrador/confirmar, `USD`/`VES`, `CASH`/`CREDIT`, vencimiento, actualizar costo, anular), **Cuentas por Pagar** (KPIs, alertas de vencidas y próximas a vencer, filtros y modal de abono en moneda única) y **Proveedores** (buscador, alta, edición y estado).
- [x] 3.3 Actualizar `frontend/src/routes/index.tsx` para mostrar indicador/alerta de Cuentas por Pagar vencidas o próximas a vencer (solo `ADMIN`) con acceso directo a `/compras`.
- [x] 3.4 Crear `frontend/src/test/compras.test.tsx` cubriendo: bloqueo para `OPERATOR`, creación/confirmación de compra, visualización de alertas de vencimiento en CxP, filtrado estricto de métodos de pago por moneda al registrar abono y gestión de proveedores; ejecutar `npx tsc --noEmit`, `npm test -- --run` y `npm run build` sin errores.

## Workflow follow-up

- Al concluir y verificar todas las pruebas de backend y el build de frontend en la fase `apply`, archivar el cambio con OpenSpec (`archive`), sincronizar `openspec/specs/` y marcar `07-compras-cxp` como `Completado` en `docs/mvp-backlog.md`.
