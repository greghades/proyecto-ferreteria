# ui-pos-cash-dashboard Specification

## Purpose
Define el comportamiento de las pantallas `/pos` (Punto de Venta) y `/` (Dashboard y Resumen Diario de Caja) conectadas a la API real, incluyendo el comprobante interno no fiscal imprimible de Ferretería V&M y los controles RBAC.

## Requirements

### Requirement: Pantalla de Punto de Venta (/pos) conectada a la API real con pagos mixtos y RBAC
La pantalla `/pos` SHALL operar íntegramente contra la API real (`/api/products`, `/api/payment-methods`, `/api/sales`) eliminando toda dependencia de `useStore()` y métodos de pago simulados. SHALL permitir buscar productos en tiempo real mostrando stock disponible y badge `"Precio pendiente"` (bloqueando su adición al carrito), elegir presentación vendible si existe, cobrar con los 6 métodos reales en pagos simples o mixtos con cálculo de restante/vuelto en tiempo real, aplicar automáticamente `offer_price_usd` solo cuando todos los pagos sean en `USD`, y mostrar el control de precio negociado por línea exclusivamente cuando la sesión autenticada sea `ADMIN`.

#### Scenario: Cajero OPERATOR opera el POS sin ver controles de negociación ni costos
- **WHEN** un usuario con rol `OPERATOR` abre `/pos` y agrega productos al carrito
- **THEN** visualiza el buscador, precios regulares/oferta, stock disponible y panel de cobro con los 6 métodos reales, pero el DOM **no renderiza** campos para negociar precio ni columnas de costo/margen ni botones de anulación

#### Scenario: Bloqueo visual de producto con Precio pendiente o sin stock en /pos
- **WHEN** el buscador de `/pos` devuelve un producto con `pricePending = true` o `stock = 0`
- **THEN** el resultado muestra el badge correspondiente (`"Precio pendiente"` o `"Sin stock"`) e impide agregarlo al carrito con un aviso claro

#### Scenario: ADMIN negocia un precio en el carrito y confirma venta mixta
- **WHEN** un `ADMIN` modifica el precio unitario de una línea en `/pos`, agrega pagos combinados (`Efectivo USD` + `Punto de Venta`) que cubren el total y pulsa **Confirmar venta**
- **THEN** la aplicación envía `POST /api/sales` con `negotiatedUnitPriceUsd` y ambos pagos, muestra el comprobante confirmado, limpia el carrito y refresca el stock disponible

---

### Requirement: Comprobante interno no fiscal imprimible con identidad Ferretería V&M
Al confirmar una venta o al consultar una venta existente, el sistema SHALL mostrar un modal de **Comprobante Interno (No Fiscal)** con soporte `@media print` que incluya: logo oficial de **Ferretería V&M** (`/logo-vm.png`, renderizado en escala de grises al imprimir), eslogan *"Construimos tus sueños"*, número de comprobante (`VTA-XXXXXX`), fecha/hora, cajero, tasa BCV aplicada, detalle de ítems (cantidad, presentación, precio unitario y subtotal), total en `USD` y `VES`, desglose de métodos de pago recibidos, vuelto (si aplica) y botón **Imprimir**.

#### Scenario: Impresión limpia del comprobante desde el navegador
- **WHEN** el usuario abre el comprobante de una venta confirmada y pulsa **Imprimir**
- **THEN** se invoca `window.print()` y las reglas `@media print` ocultan la barra lateral, botones y controles de pantalla, imprimiendo únicamente el comprobante de **Ferretería V&M** con el logo en escala de grises

---

### Requirement: Historial de ventas del día y anulación exclusiva de ADMIN
La interfaz SHALL permitir consultar las ventas recientes del día con acceso a reimprimir su comprobante y ofrecer el botón **Anular venta** exclusivamente para `ADMIN` (abriendo un diálogo que exige motivo obligatorio e invoca `POST /api/sales/{id}/cancel`).

#### Scenario: ADMIN anula una venta desde la interfaz con motivo obligatorio
- **WHEN** un `ADMIN` hace clic en **Anular** sobre una venta `CONFIRMED`, escribe un motivo y confirma
- **THEN** la aplicación envía `POST /api/sales/{id}/cancel`, actualiza el estado visual a `Anulada`, y refresca el Resumen Diario de Caja y el stock disponible

---

### Requirement: Dashboard y Resumen Diario de Caja (/) conectado a la API real (solo ADMIN)
La ruta `/` (`<AdminOnly>`) SHALL operar íntegramente contra la API real (`/api/cash-summary`, `/api/products`, `/api/inventory/low-stock`, `/api/inventory/movements`, `/api/sales`) eliminando `useStore()`. SHALL mostrar KPIs reales del día, un panel de **Resumen Diario de Caja** con selector de fecha, totales cobrados en `USD` y `VES`, tabla desglosada por método de pago, tabla de últimos movimientos de inventario, tabla de ventas recientes (con ver comprobante / anular) y alertas de stock bajo.

#### Scenario: ADMIN consulta el Dashboard y cambia la fecha del Resumen Diario de Caja
- **WHEN** un `ADMIN` abre `/` y selecciona una fecha en el Resumen Diario de Caja
- **THEN** la pantalla consulta `GET /api/cash-summary?date=...` y muestra los totales por moneda y el desglose por cada método de pago real sin datos simulados
