# ui-customers-ar Specification (Delta)

## MODIFIED Requirements

### Requirement: Pantalla de Cuentas por Cobrar y Clientes (/cobrar) conectada a la API real
La aplicación SHALL exponer la ruta `/cobrar` en la navegación lateral con la etiqueta **`Cuentas por cobrar`** (accesible para `ADMIN` y `OPERATOR`) y mostrar **`Cuentas por cobrar`** como título principal (`PageHeader`) y título de documento (`meta`), manteniendo las dos pestañas: **Cuentas por Cobrar** (KPIs de saldo pendiente USD/VES y vencidas, filtros por estado/moneda/búsqueda/vencidas, tabla de deudas y modal de detalle + registro de abono con métodos de pago filtrados estrictamente a la moneda de la deuda) y **Clientes** (buscador, listado, creación y edición de clientes).

#### Scenario: Usuario visualiza "Cuentas por cobrar" en la navegación y encabezado de /cobrar
- **WHEN** un `ADMIN` u `OPERATOR` inicia sesión y navega a `/cobrar`
- **THEN** el menú lateral muestra el enlace `Cuentas por cobrar` apuntando a `/cobrar` y la página muestra el título `Cuentas por cobrar`
