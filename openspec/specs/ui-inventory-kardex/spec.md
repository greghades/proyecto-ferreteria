# ui-inventory-kardex Specification

## Purpose

Define los requisitos de la pantalla `/inventario` exclusiva para `ADMIN`, conectada a la API real de inventario para registrar entradas, salidas y ajustes manuales por conteo físico (sin calibración por peso), visualizar alertas de stock bajo o agotado y consultar el Kardex filtrable.

## Requirements

### Requirement: Acceso exclusivo ADMIN y conexión a la API real sin calibración por peso
El frontend SHALL restringir la ruta `/inventario` exclusivamente al rol `ADMIN`, consumir únicamente los endpoints reales de inventario y catálogo sin datos simulados, y excluir cualquier control o texto de calibración por peso (Fuera de Alcance).

#### Scenario: Bloqueo de pantalla de inventario para OPERATOR
- **WHEN** un usuario autenticado con rol `OPERATOR` navega a `/inventario`
- **THEN** la aplicación muestra la vista de acceso restringido sin renderizar el formulario de ajustes ni el Kardex y sin emitir peticiones a `/api/inventory/**`

#### Scenario: Carga inicial de inventario real para ADMIN sin calibración por peso
- **WHEN** un usuario autenticado con rol `ADMIN` accede a `/inventario`
- **THEN** la pantalla consulta los productos reales, las alertas de stock bajo y el Kardex desde la API, y el DOM no contiene referencias a `"calibración"` ni controles de pesaje

### Requirement: Formulario de entradas, salidas y ajustes manuales con previsualización
El frontend SHALL permitir al `ADMIN` registrar movimientos manuales de tipo `Entrada`, `Salida` o `Ajuste por conteo físico` buscando y seleccionando el producto mediante una caja de texto por código o nombre (con tarjeta de producto seleccionado y opción de cambio rápido, sin usar un `<select>` nativo de catálogo completo), eligiendo unidad base o presentación válida, cantidad (respetando `allowsFraction`) y motivo obligatorio, mostrando en tiempo real el saldo `antes → después` y bloqueando saldos negativos.

#### Scenario: Búsqueda rápida por texto y selección de producto en el formulario
- **WHEN** un `ADMIN` escribe un código o parte del nombre en la caja de búsqueda de producto del formulario de `/inventario`
- **THEN** el formulario muestra una lista acotada de coincidencias con código, nombre y existencia actual (`StockBadge`), y al hacer clic en una coincidencia (o presionar `Enter`) fija el producto seleccionado mostrando su tarjeta resumen con botón para cambiarlo

#### Scenario: Registro exitoso de movimiento manual con actualización de Kardex y stock
- **WHEN** un `ADMIN` busca y selecciona un producto en `/inventario`, elige `Entrada`, ingresa cantidad válida y motivo obligatorio y confirma el formulario
- **THEN** el frontend envía `POST /api/inventory/movements`, muestra notificación con la variación aplicada y refresca inmediatamente las existencias, alertas de stock bajo y tabla de Kardex

#### Scenario: Previsualización y bloqueo preventivo de stock negativo o fracción no permitida
- **WHEN** un `ADMIN` selecciona `Salida` e ingresa una cantidad que dejaría la existencia resultante menor que cero, o ingresa decimales en una unidad con `allowsFraction = false`
- **THEN** el formulario advierte el error de validación y bloquea el envío antes de modificar datos

### Requirement: Panel de alertas de stock bajo y Kardex filtrable
El frontend SHALL mostrar en `/inventario` una barra resumen de alertas de stock bajo y agotados **colapsada por defecto** (diferenciando stock en `0` con rojo peligro y `0 < stock <= minimumStock` con ámbar advertencia) que al desplegarse presente filtros rápidos (`Todos`, `Stock bajo (> 0)`, `Agotados (0)`), un buscador interno por código/nombre y un listado con altura máxima fija y scroll interno (sin empujar fuera de vista el formulario ni el Kardex), junto con la tabla de Kardex filtrable por texto de producto, tipo de movimiento y origen.

#### Scenario: Estado inicial colapsado del panel de alertas con contadores visibles
- **WHEN** el `ADMIN` accede a `/inventario` existiendo productos agotados o con stock bajo
- **THEN** la barra superior de alertas muestra únicamente los contadores (`agotados` y `stock bajo`) y el control para desplegar (`Ver alertas`), manteniendo ocultos los ítems individuales por defecto para que el formulario de movimientos y el Kardex sean inmediatamente visibles

#### Scenario: Despliegue, filtrado por severidad/texto y selección rápida con scroll acotado
- **WHEN** el `ADMIN` despliega el panel de alertas, filtra por `"Stock bajo"` (`> 0`), `"Agotados"` (`0`) o escribe en el buscador de alertas, y hace clic sobre un producto en alerta
- **THEN** el listado desplazable (`overflow-y-auto` con altura máxima acotada) muestra únicamente las alertas coincidentes y al seleccionar un producto lo carga automáticamente en el formulario de movimiento manual

#### Scenario: Filtrado del Kardex de movimientos
- **WHEN** el `ADMIN` filtra el Kardex por código/nombre de producto, tipo (`ENTRY`, `EXIT`, `ADJUSTMENT`) u origen (`MANUAL`, `PURCHASE`, `SALE`, `EXCEL_IMPORT`, `CANCELLATION`)
- **THEN** la tabla de Kardex actualiza las filas consultadas desde `GET /api/inventory/movements` mostrando fecha, producto, tipo, saldo anterior, variación con signo, saldo resultante, usuario y motivo
