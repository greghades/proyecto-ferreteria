# Spec Delta: inventory-stock-movements

## Purpose

Define el control transaccional de existencias en unidad base, la trazabilidad obligatoria de entradas, salidas y ajustes manuales en el Kardex con auditoría, la conversión por presentaciones respetando `allows_fraction`, el bloqueo estricto de stock negativo, las alertas de stock bajo y la restricción exclusiva al rol `ADMIN`.

## ADDED Requirements

### Requirement: Trazabilidad transaccional e invariante de stock único en unidad base
El sistema SHALL mantener una única existencia por producto en unidad base (`NUMERIC(14,4)`) inicializada en `0.0000` y prohibir su edición directa, exigiendo que toda variación registre atómicamente un movimiento inmutable (`ENTRY`, `EXIT` o `ADJUSTMENT`) con saldo anterior, variación con signo, saldo resultante, usuario, motivo y evento en `audit_logs`.

#### Scenario: Inicialización en cero de existencias para productos existentes y nuevos
- **WHEN** se aplica la migración del módulo de inventario o un `ADMIN` crea un nuevo producto en el catálogo
- **THEN** el producto cuenta con un registro de existencia inicial `0.0000` en unidad base sin movimientos ficticios en el Kardex

#### Scenario: Registro atómico de entrada manual en unidad base
- **WHEN** un `ADMIN` envía `POST /api/inventory/movements` con `productId`, `movementType: "ENTRY"`, `quantity: 25.0000` y `reason: "Ingreso inicial por conteo"` sobre un producto con existencia `0.0000`
- **THEN** el backend registra el movimiento con `referenceType = "MANUAL"`, `quantityBefore = 0.0000`, `quantityBaseSigned = 25.0000` y `quantityAfter = 25.0000`, actualiza la existencia a `25.0000`, persiste la auditoría en `audit_logs` y responde `201 Created`

#### Scenario: Ajuste manual por conteo físico con auditoría
- **WHEN** un `ADMIN` envía `POST /api/inventory/movements` con `movementType: "ADJUSTMENT"`, `quantity: 18.0000` (conteo físico real) y `reason: "Conteo físico: merma detectada"` sobre un producto cuya existencia actual es `25.0000`
- **THEN** el backend calcula `quantityBaseSigned = -7.0000`, guarda el movimiento con `quantityBefore = 25.0000` y `quantityAfter = 18.0000`, actualiza la existencia a `18.0000`, registra el ajuste en `audit_logs` y responde `201 Created`

#### Scenario: Rechazo de movimiento sin variación neta o sin motivo
- **WHEN** un `ADMIN` envía un movimiento con `reason` vacío o un `ADJUSTMENT` cuyo conteo físico coincide exactamente con la existencia actual (`quantityBaseSigned = 0`)
- **THEN** el backend responde `400 Bad Request` y no inserta movimientos ni modifica la existencia

### Requirement: Bloqueo estricto de stock negativo
El sistema SHALL rechazar cualquier salida o ajuste de inventario cuyo saldo resultante en unidad base sea menor que cero (`quantity_after < 0`), garantizando cero modificaciones parciales en existencias, movimientos y auditoría.

#### Scenario: Rechazo de salida manual que excede la existencia actual
- **WHEN** un `ADMIN` envía `POST /api/inventory/movements` con `movementType: "EXIT"`, `quantity: 10.0000` y `reason: "Merma"` para un producto cuya existencia actual es `6.0000`
- **THEN** el backend rechaza la operación con `400 Bad Request` indicando stock insuficiente y conserva la existencia intacta en `6.0000` sin registrar movimientos

#### Scenario: Rechazo de ajuste por conteo físico negativo
- **WHEN** un `ADMIN` envía `POST /api/inventory/movements` con `movementType: "ADJUSTMENT"` y `quantity: -1.0000`
- **THEN** el backend responde `400 Bad Request` y no altera la base de datos

#### Scenario: Salida manual válida que deja la existencia exactamente en cero
- **WHEN** un `ADMIN` envía `POST /api/inventory/movements` con `movementType: "EXIT"`, `quantity: 6.0000` y `reason: "Daño"` para un producto con existencia `6.0000`
- **THEN** el backend registra el movimiento con `quantityBaseSigned = -6.0000` y `quantityAfter = 0.0000` y responde `201 Created`

### Requirement: Conversión por presentaciones y validación de fraccionamiento
El sistema SHALL convertir entradas y salidas manuales registradas en presentaciones del producto hacia su unidad base multiplicando por el factor configurado, y SHALL validar `allows_fraction` rechazando cantidades decimales cuando la unidad seleccionada o la unidad base no admitan fracciones.

#### Scenario: Entrada manual expresada en presentación configurada del producto
- **WHEN** un `ADMIN` envía `POST /api/inventory/movements` con `movementType: "ENTRY"`, `productUnitId` de una presentación `"Caja"` (`conversionFactorToBase = 100.0000`, `allowsFraction = false`), `quantity: 2` y `reason: "Conteo físico"`
- **THEN** el backend convierte la cantidad a `200.0000` unidades base, incrementa la existencia en `200.0000` y responde `201 Created`

#### Scenario: Rechazo de cantidad decimal en unidad no fraccionable
- **WHEN** un `ADMIN` envía un movimiento con `quantity: 1.5` sobre un producto o presentación cuya unidad tiene `allowsFraction = false` (ej. `Unidad / UND` o `Caja / CAJ`)
- **THEN** el backend responde `400 Bad Request` indicando que la unidad no admite cantidades fraccionadas

#### Scenario: Aceptación de cantidad decimal en unidad fraccionable
- **WHEN** un `ADMIN` envía un movimiento con `movementType: "ENTRY"`, `quantity: 12.7500` y `reason: "Ingreso rollo parcial"` sobre un producto cuya unidad base tiene `allowsFraction = true` (ej. `Metro / m`)
- **THEN** el backend incrementa la existencia en `12.7500` con precisión exacta a 4 decimales y responde `201 Created`

### Requirement: Consulta de Kardex, alertas de stock bajo y control de acceso ADMIN
El sistema SHALL restringir exclusivamente al rol `ADMIN` los endpoints de registro de movimientos manuales, consulta de Kardex filtrable y listado de alertas de stock bajo (`quantity_base <= minimum_stock`), rechazando con `403 Forbidden` cualquier petición del rol `OPERATOR`.

#### Scenario: Consulta de Kardex filtrada por producto, tipo y origen
- **WHEN** un `ADMIN` solicita `GET /api/inventory/movements` con filtros opcionales `q`, `productId`, `movementType` o `referenceType`
- **THEN** el backend responde `200 OK` con los movimientos coincidentes ordenados del más reciente al más antiguo, incluyendo fecha/hora, código y nombre del producto, abreviatura de unidad base, tipo, origen, saldo anterior, variación con signo, saldo resultante, nombre del usuario responsable y motivo

#### Scenario: Consulta de alertas de stock bajo
- **WHEN** un `ADMIN` solicita `GET /api/inventory/low-stock`
- **THEN** el backend responde `200 OK` con todos los productos activos cuya existencia actual cumple `currentStock <= minimumStock`, indicando `currentStock`, `minimumStock`, `outOfStock` (`currentStock == 0`) y unidad base

#### Scenario: Bloqueo de acceso a endpoints de inventario para OPERATOR
- **WHEN** un usuario autenticado con rol `OPERATOR` envía `GET /api/inventory/movements`, `GET /api/inventory/low-stock` o `POST /api/inventory/movements`
- **THEN** el backend responde `403 Forbidden` y no ejecuta ninguna modificación
