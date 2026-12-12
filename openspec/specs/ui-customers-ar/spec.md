# ui-customers-ar Specification

## Purpose
Define la interfaz de usuario para ventas a crédito en `/pos` y la pantalla `/cobrar` (`Cuentas por cobrar`) conectada a la API real.

## Requirements

### Requirement: Modo Crédito en /pos con cliente obligatorio y moneda única fija
La pantalla `/pos` SHALL ofrecer un selector de condición de venta (**Contado** vs. **Crédito**). Al seleccionar **Crédito**, la interfaz SHALL ocultar el panel de pagos mixtos, exigir la selección de un cliente (o creación rápida desde el POS), obligar a elegir una sola moneda fija (`USD` o `VES`) sin permitir mezcla de monedas, permitir ingresar fecha de vencimiento opcional, aplicar `offer_price_usd` únicamente si la moneda elegida es `USD`, y enviar `POST /api/sales` con `paymentCondition = 'CREDIT'`.

#### Scenario: Cajero registra venta a crédito en USD desde /pos
- **WHEN** un usuario selecciona condición **Crédito**, elige un cliente, selecciona moneda **USD**, agrega un producto con `offer_price_usd` y pulsa **Confirmar venta a crédito**
- **THEN** la aplicación envía `POST /api/sales` con `paymentCondition: "CREDIT"`, `currency: "USD"`, `customerId` y `payments: []`, muestra el comprobante generado y limpia el carrito

### Requirement: Pantalla de Cuentas por Cobrar y Clientes (/cobrar) conectada a la API real
La aplicación SHALL exponer la ruta `/cobrar` en la navegación lateral con la etiqueta **`Cuentas por cobrar`** (accesible para `ADMIN` y `OPERATOR`) y mostrar **`Cuentas por cobrar`** como título principal (`PageHeader`), con dos pestañas: **Cuentas por Cobrar** (KPIs de saldo pendiente USD/VES y vencidas, filtros por estado/moneda/búsqueda/vencidas, tabla de deudas y modal de detalle + registro de abono con métodos de pago filtrados estrictamente a la moneda de la deuda) y **Clientes** (buscador, listado, creación y edición de clientes).

#### Scenario: Operador registra un abono en /cobrar viendo solo métodos de la moneda de la deuda
- **WHEN** un `OPERATOR` abre `/cobrar`, selecciona una cuenta por cobrar en `USD` y abre el diálogo de abono
- **THEN** el selector de método de pago muestra únicamente métodos en `USD` (`Zelle`, `Binance`, `Efectivo USD`), oculta métodos en `VES`, y al confirmar el abono actualiza el saldo pendiente y el estado de la deuda

#### Scenario: Usuario visualiza "Cuentas por cobrar" en la navegación y encabezado de /cobrar
- **WHEN** un `ADMIN` u `OPERATOR` inicia sesión y navega a `/cobrar`
- **THEN** el menú lateral muestra el enlace `Cuentas por cobrar` apuntando a `/cobrar` y la página muestra el título `Cuentas por cobrar`
