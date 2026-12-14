# exchange-rates Specification

## Purpose
Define la gestión de la tasa de cambio USD/VES en modo *offline-first* con precisión decimal exacta (`BigDecimal` / `NUMERIC(14,4)`), inmutabilidad histórica, registro manual exclusivo de `ADMIN` y consulta BCV tolerante a desconexión.

## Requirements

### Requirement: Consulta de tasa de cambio vigente e historial
El sistema SHALL exponer la tasa de cambio USD/VES vigente (registro más reciente en `exchange_rates`) y su historial reciente a cualquier usuario autenticado (`ADMIN` u `OPERATOR`) usando precisión decimal exacta (`BigDecimal` / `NUMERIC(14,4)`).

#### Scenario: Consulta de tasa vigente autenticado
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) solicita `GET /api/exchange-rates/current`
- **THEN** el backend responde `200 OK` con `id`, `referenceDate`, `source` (`BCV` o `MANUAL`), `rateVesPerUsd` (con 4 decimales exactos) y `recordedAt`

#### Scenario: Consulta de historial de tasas
- **WHEN** un usuario autenticado solicita `GET /api/exchange-rates/history`
- **THEN** el backend responde `200 OK` con la lista de tasas ordenadas de la más reciente a la más antigua

### Requirement: Registro manual de tasa de cambio (Exclusivo ADMIN)
El sistema SHALL permitir únicamente al rol `ADMIN` registrar una nueva tasa manual USD/VES mayor que cero, insertando siempre un nuevo registro inmutable sin sobrescribir tasas anteriores.

#### Scenario: Registro manual válido por ADMIN
- **WHEN** un `ADMIN` envía `POST /api/exchange-rates/manual` con `rateVesPerUsd > 0` (ej. `248.5000`) y `referenceDate` opcional (por defecto fecha actual)
- **THEN** el backend inserta un nuevo registro en `exchange_rates` con `source = "MANUAL"`, `created_by_user_id` del administrador, registra el evento en `audit_logs` y responde `201 Created` con la nueva tasa vigente sin modificar registros históricos previos

#### Scenario: Rechazo de tasa inválida (cero o negativa)
- **WHEN** un `ADMIN` envía `POST /api/exchange-rates/manual` con `rateVesPerUsd <= 0` o nulo
- **THEN** el backend responde `400 Bad Request` con el detalle de validación y no inserta ningún registro

#### Scenario: Rechazo a OPERATOR al intentar modificar tasa manual
- **WHEN** un `OPERATOR` envía `POST /api/exchange-rates/manual`
- **THEN** el backend responde `403 Forbidden`

### Requirement: Sincronización BCV con fallo silencioso offline
El sistema SHALL consultar la tasa oficial del BCV mediante el endpoint JSON oficial de DolarApi Venezuela (`https://ve.dolarapi.com/v1/dolares/oficial`, configurable por `app.bcv.url`) usando precisión decimal exacta (`BigDecimal` a 4 decimales sobre `promedio`) y fecha de referencia (`referenceDate`) derivada de `fechaActualizacion` en zona horaria `America/Caracas`, operando en modo degradado seguro sin errores fatales cuando no haya conexión a Internet o el servicio externo no responda.

#### Scenario: Sincronización BCV exitosa con conexión
- **WHEN** un `ADMIN` solicita `POST /api/exchange-rates/sync-bcv` y DolarApi responde `200 OK` con `promedio > 0` y `fechaActualizacion` válida
- **THEN** el backend normaliza `promedio` a `BigDecimal` con 4 decimales, deriva `referenceDate` en zona horaria `America/Caracas`, guarda un registro `source = "BCV"` en `exchange_rates` (evitando duplicados si el último registro `BCV` ya tiene el mismo `referenceDate` y `rateVesPerUsd`), registra el evento en `audit_logs` cuando inserta un cambio y responde `200 OK` con `synced: true` y la `currentRate` vigente

#### Scenario: Sincronización BCV sin Internet o servicio caído (fallo silencioso)
- **WHEN** un `ADMIN` solicita `POST /api/exchange-rates/sync-bcv` y no hay conexión a Internet o ocurre timeout/error de parseo
- **THEN** el sistema no bloquea ni lanza error 500, conserva intacta la última tasa registrada y responde `200 OK` con `synced: false`, `offlineFallback: true` y la `currentRate` vigente

#### Scenario: Arranque del backend sin Internet (fallo silencioso al iniciar)
- **WHEN** el backend Spring Boot arranca con `app.bcv.sync-on-startup = true` y la consulta a DolarApi falla por ausencia de Internet, timeout o error de parseo
- **THEN** el backend completa el arranque sin errores fatales, registra un `WARN` en logs y permite operar devolviendo en `GET /api/exchange-rates/current` la última tasa guardada en `exchange_rates`

### Requirement: Sincronización automática idempotente al abrir la aplicación o consultar precios
El sistema SHALL exponer `POST /api/exchange-rates/sync-bcv/auto` accesible a cualquier usuario autenticado (`ADMIN` u `OPERATOR`) para mantener la tasa BCV actualizada automáticamente respetando un *cooldown* configurable en servidor, la inmutabilidad de tasas manuales registradas el mismo día y el modo *offline-first*.

#### Scenario: Sincronización automática actualiza la tasa cuando hay cambio en DolarApi
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) invoca `POST /api/exchange-rates/sync-bcv/auto`, no existe una tasa `MANUAL` vigente registrada hoy, ha transcurrido el *cooldown* configurado y DolarApi devuelve una tasa distinta a la última registrada
- **THEN** el backend guarda un nuevo registro inmutable en `exchange_rates` con `source = "BCV"`, registra el evento en `audit_logs` y responde `200 OK` con `synced: true` y la nueva `currentRate`

#### Scenario: Sincronización automática respeta tasa manual del día actual
- **WHEN** un usuario autenticado invoca `POST /api/exchange-rates/sync-bcv/auto` y la tasa vigente actual tiene `source = "MANUAL"` con `referenceDate` igual al día actual en `America/Caracas`
- **THEN** el backend NO sobrescribe la tasa manual, no consulta ni reemplaza el valor vigente y responde `200 OK` con `synced: false`, `offlineFallback: false` y la tasa `MANUAL` vigente

#### Scenario: Sincronización automática idempotente y con cooldown
- **WHEN** un usuario autenticado invoca `POST /api/exchange-rates/sync-bcv/auto` dentro de la ventana de *cooldown* o cuando DolarApi devuelve el mismo `rateVesPerUsd` y `referenceDate` que el último registro `BCV`
- **THEN** el backend no inserta filas duplicadas en `exchange_rates` ni entradas redundantes en `audit_logs` y responde `200 OK` devolviendo la `currentRate` vigente

#### Scenario: Sincronización automática sin conexión (fallo silencioso)
- **WHEN** un usuario autenticado invoca `POST /api/exchange-rates/sync-bcv/auto` y no hay conexión a Internet o DolarApi falla
- **THEN** el backend no devuelve error HTTP 5xx, conserva intacta la última tasa registrada y responde `200 OK` con `synced: false`, `offlineFallback: true` y la `currentRate` vigente

### Requirement: Preservación histórica de la tasa del día en operaciones y consultas
El sistema SHALL garantizar que las tasas registradas en `exchange_rates` permanezcan inmutables por fecha (`referenceDate`) y que ningún cambio posterior de tasa (automático o manual) altere `exchange_rate_value` ni los montos históricos de ventas, compras, cuentas por cobrar, cuentas por pagar ni abonos ya registrados.

#### Scenario: Cambio de tasa no altera registros históricos previos
- **WHEN** se registra una nueva tasa (vía `sync-bcv`, `sync-bcv/auto` o `manual`) después de haber confirmado ventas o compras con una tasa anterior
- **THEN** las consultas de historial (`GET /api/exchange-rates/history`, ventas, compras y comprobantes) continúan devolviendo la tasa exacta correspondiente al día/momento en que cada operación fue registrada
