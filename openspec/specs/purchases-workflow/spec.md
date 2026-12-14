# purchases-workflow Specification

## Purpose
Define el ciclo de vida de compras a proveedores (`DRAFT` → `CONFIRMED` → `CANCELLED`), la entrada automática a inventario (`PURCHASE`), la actualización opcional de costos en catálogo y la reversión auditable, exclusivo para `ADMIN`.

## Requirements

### Requirement: Ciclo de vida de compras (DRAFT → CONFIRMED → CANCELLED) exclusivo para ADMIN
El sistema SHALL exponer `/api/purchases` exclusivamente para `ADMIN` permitiendo crear compras en borrador (`DRAFT`) o confirmarlas directamente (`CONFIRMED`), editar borradores (`PUT /api/purchases/{id}`), confirmar borradores (`POST /api/purchases/{id}/confirm`) y anular compras (`POST /api/purchases/{id}/cancel` con motivo obligatorio). Las compras a crédito (`CREDIT`) SHALL exigir `dueDate` obligatorio.

#### Scenario: Crear compra en borrador no modifica inventario ni crea CxP
- **WHEN** un `ADMIN` envía `POST /api/purchases` con `confirmImmediately = false` para un proveedor activo y 10 unidades de un producto
- **THEN** el sistema responde `201 Created` con `purchaseStatus = 'DRAFT'`, sin modificar `product_stock` ni insertar registros en `inventory_movements` ni `accounts_payable`

#### Scenario: Confirmar compra incrementa inventario, actualiza costo opcionalmente y genera CxP
- **WHEN** un `ADMIN` confirma una compra `CREDIT` en `USD` por 10 unidades a costo unitario `12.0000` USD con `updateCatalogCost = true` y `dueDate = 2026-12-20`
- **THEN** el sistema cambia `purchaseStatus` a `CONFIRMED`, registra un movimiento `ENTRY` (`reference_type = 'PURCHASE'`) incrementando `product_stock` en `10.0000`, actualiza `products.reference_unit_cost_base_usd` a `12.000000` recalculando `sale_price` según `markup_pct`, y crea una fila en `accounts_payable` con `currency = 'USD'`, `original_amount = 120.0000`, `outstanding_amount = 120.0000` y `status = 'UNPAID'`

#### Scenario: Anulación de compra confirmada devuelve stock y bloquea si no hay stock suficiente o si existen pagos
- **WHEN** un `ADMIN` intenta anular una compra `CONFIRMED` sin pagos y con stock suficiente
- **THEN** el sistema marca `purchases` y `accounts_payable` como `CANCELLED`, registra un movimiento `EXIT` (`reference_type = 'CANCELLATION'`) descontando `quantity_base` del stock y registra auditoría; si ya existen pagos en `supplier_payments` o si el stock resultante sería negativo, rechaza con `400 Bad Request`
