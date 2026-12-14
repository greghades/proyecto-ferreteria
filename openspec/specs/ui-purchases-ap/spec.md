# ui-purchases-ap Specification

## Purpose
Define la pantalla `/compras` conectada a la API real (Compras, Cuentas por Pagar con alertas de vencimiento y Proveedores) exclusiva para `ADMIN`.

## Requirements

### Requirement: Pantalla de Compras, Cuentas por Pagar y Proveedores (/compras) exclusiva para ADMIN
La aplicación SHALL conectar la ruta `/compras` (bajo `<AdminOnly>`) a la API real sin usar datos simulados, ofreciendo tres pestañas: **Compras** (buscador de productos en tiempo real, crear borrador o confirmar compra en `USD`/`VES`, `CASH`/`CREDIT` con fecha de vencimiento obligatoria en crédito, actualización opcional de costos, confirmar borradores y anular compras), **Cuentas por Pagar** (KPIs, alertas visuales de cuentas vencidas y próximas a vencer, filtros y modal de detalle + abono con métodos de pago filtrados estrictamente a la moneda de la deuda) y **Proveedores** (buscador, alta, edición y activación/desactivación).

#### Scenario: ADMIN registra una compra a crédito, visualiza alerta de vencimiento y registra un abono
- **WHEN** un `ADMIN` abre `/compras`, confirma una compra a crédito en `USD` con fecha de vencimiento, cambia a la pestaña **Cuentas por Pagar** y abre el modal de abono
- **THEN** la aplicación muestra la obligación pendiente con su indicador de vencimiento, filtra el selector de métodos de pago únicamente a métodos `USD`, y al confirmar el abono actualiza el saldo pendiente desde la API
