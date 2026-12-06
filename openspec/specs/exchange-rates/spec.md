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
El sistema SHALL intentar consultar la tasa oficial del BCV cuando el `ADMIN` lo solicite (o de forma no bloqueante al iniciar), operando en modo degradado seguro sin errores fatales cuando no haya conexión a Internet o el servicio externo no responda.

#### Scenario: Sincronización BCV exitosa con conexión
- **WHEN** un `ADMIN` solicita `POST /api/exchange-rates/sync-bcv` y el servicio BCV responde con una tasa válida mayor que cero
- **THEN** el backend guarda un nuevo registro en `exchange_rates` con `source = "BCV"`, registra el evento en `audit_logs` y responde `200 OK` con `synced: true` y la nueva `currentRate`

#### Scenario: Sincronización BCV sin Internet o servicio caído (fallo silencioso)
- **WHEN** un `ADMIN` solicita `POST /api/exchange-rates/sync-bcv` y no hay conexión a Internet o ocurre timeout/error de parseo
- **THEN** el sistema no bloquea ni lanza error 500, conserva intacta la última tasa registrada y responde `200 OK` con `synced: false`, `offlineFallback: true` y la `currentRate` vigente

#### Scenario: Arranque del backend sin Internet (fallo silencioso al iniciar)
- **WHEN** el backend Spring Boot arranca con `app.bcv.sync-on-startup = true` y la consulta al BCV falla por ausencia de Internet, timeout o error de parseo
- **THEN** el backend completa el arranque sin errores fatales, registra un `WARN` en logs y permite operar devolviendo en `GET /api/exchange-rates/current` la última tasa guardada en `exchange_rates`
