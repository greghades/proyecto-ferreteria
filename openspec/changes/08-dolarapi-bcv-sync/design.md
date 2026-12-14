# Design: 08-dolarapi-bcv-sync

## Context

El módulo `exchangerate` ya persiste tasas inmutables en PostgreSQL (`exchange_rates` con `reference_date`, `source`, `rate_ves_per_usd`, `recorded_at`, `created_by_user_id`), registra auditoría en `audit_logs`, realiza una sincronización al arranque (`BcvStartupSyncListener`) y expone `GET /current`, `GET /history`, `POST /manual` y `POST /sync-bcv`. Sin embargo, `app.bcv.url` apunta todavía al HTML de `https://www.bcv.org.ve/` y el frontend solo lee `GET /current` al cargar sin disparar actualización automática al abrir la app ni al entrar a `/catalogo`, además de no exponer en la UI el historial diario de tasas (`GET /history`). Ver `proposal.md` para la motivación y las especificaciones delta en `specs/` para los contratos de comportamiento.

## Goals / Non-Goals

**Goals:**
- Integrar `GET https://ve.dolarapi.com/v1/dolares/oficial` como fuente BCV por defecto en `HttpBcvRateClient`, parseando `promedio` con `BigDecimal` (4 decimales) y `fechaActualizacion` a `LocalDate` en `America/Caracas`.
- Proveer un endpoint `POST /api/exchange-rates/sync-bcv/auto` accesible a `ADMIN` y `OPERATOR` que sea idempotente, respete un *cooldown* en servidor y nunca sobrescriba una tasa `MANUAL` vigente del día actual.
- Asegurar que el frontend dispare `sync-bcv/auto` de forma no bloqueante al abrir la app, iniciar sesión y entrar a `/catalogo`, actualizando de inmediato todos los precios VES (vía `AuthContext` + invalidación de React Query).
- Mostrar el historial diario de tasas en la barra superior (`AppShell`) y confirmar que los historiales de ventas y compras muestren siempre la tasa del día (`exchangeRateValue`) con la que se registró cada operación.

**Non-Goals:**
- No se crean nuevas tablas ni migraciones Flyway (`exchange_rates` ya soporta todo el modelo requerido).
- No se recalculan ni modifican documentos históricos ya confirmados (`sales`, `purchases`, `accounts_receivable`, `accounts_payable`, pagos/abonos).
- No se introducen llamadas directas del navegador a `ve.dolarapi.com` (todo pasa por el backend para centralizar auditoría, precisión `BigDecimal`, caché/*cooldown*, CORS y modo *offline-first*).

## Decisions

1. **Consumo exclusivo desde el backend (`ve.dolarapi.com/v1/dolares/oficial`):**
   - *Decisión:* Configurar `app.bcv.url=${APP_BCV_URL:https://ve.dolarapi.com/v1/dolares/oficial}` y evolucionar `BcvRateClient` para retornar `Optional<BcvQuote>` (`BigDecimal rateVesPerUsd`, `LocalDate referenceDate`, `Instant sourceUpdatedAt`) en lugar de solo `Optional<BigDecimal>`.
   - *Parseo numérico seguro:* Leer `promedio` con `node.decimalValue()` (si es numérico JSON) o `new BigDecimal(clean)` (si es texto), escalando a 4 decimales con `RoundingMode.HALF_UP`, sin usar `double`/`float`. Parsear `fechaActualizacion` como `Instant.parse(...)` convertido a `ZoneId.of("America/Caracas").toLocalDate()`, con respaldo `LocalDate.now(CARACAS_ZONE)`.
   - *Alternativa descartada:* Consultar DolarApi desde el frontend. Se descarta porque duplicaría lógica, rompería la fuente única de verdad en PostgreSQL y expondría errores de red/CORS al mostrador.

2. **Endpoint dedicado `POST /api/exchange-rates/sync-bcv/auto` vs reutilizar `POST /sync-bcv`:**
   - *Decisión:* Mantener `POST /api/exchange-rates/sync-bcv` exclusivo de `ADMIN` (sincronización forzada explícita, capaz de reemplazar incluso una tasa `MANUAL` de hoy) y agregar `POST /api/exchange-rates/sync-bcv/auto` permitido para cualquier usuario autenticado (`ADMIN` u `OPERATOR`).
   - *Reglas de `sync-bcv/auto`:*
     1. Si la tasa más reciente tiene `source == MANUAL` y `referenceDate == hoy (America/Caracas)`, retorna `synced: false, offlineFallback: false` conservando la tasa manual del día.
     2. Si el último intento de *auto-sync* ocurrió hace menos de `app.bcv.auto-sync-cooldown-seconds` (por defecto `300s`, configurable en `application.yml` y `0` en tests cuando se requiera), retorna `synced: false, offlineFallback: false` con la tasa actual sin llamar a DolarApi.
     3. Al consultar DolarApi, si el resultado coincide exactamente en `rateVesPerUsd` y `referenceDate` con el último registro `BCV`, retorna `synced: false, offlineFallback: false` (idempotente, sin duplicar filas ni `audit_logs`).
     4. Si la tasa cambió (o la última no era `BCV` de esa fecha), inserta nuevo registro `BCV` en `exchange_rates`, registra auditoría `BCV_AUTO_SYNC` y retorna `synced: true`.
     5. Ante error de red o timeout, responde `200 OK` con `synced: false, offlineFallback: true` y la tasa vigente.
   - *Alternativa descartada:* Ejecutar la llamada HTTP externa dentro de `GET /api/exchange-rates/current`. Se descarta para no degradar la latencia de lecturas simples ni mezclar efectos de escritura en un `GET`.

3. **Propagación de cambios de tasa e historial en Frontend:**
   - *Decisión:* `AuthProvider` expone `syncBcvAuto()` (silencioso, no bloqueante) que se invoca tras `fetchMe()` en bootstrap, tras `login()`, y desde `useEffect` al montar `/catalogo`. Cuando `exchangeRate` cambia (por `syncBcvAuto`, `syncBcvRate` o `saveManualRate`), se actualiza el contexto y se invalidan las queries de precios (`["catalog-products"]`, `["pos-products"]`, `["exchange-rate-history"]`) para garantizar recálculo inmediato en toda la app.
   - *Historial de tasas y operaciones:* El diálogo de tasa en `AppShell` se amplía para mostrar la tabla de **Historial de tasas** (`GET /api/exchange-rates/history`) tanto para `ADMIN` (junto al editor manual y botón "Consultar BCV") como para `OPERATOR` (solo lectura mediante botón de historial en el chip de tasa). Además, se verifica/agrega la columna o badge de tasa del día (`exchangeRateValue`) en el historial de ventas (`pos.tsx`) y listado de compras (`compras.tsx`).

## Risks / Trade-offs

- **[Disponibilidad o rate-limit de DolarApi]** → Mitigado con *cooldown* configurable en servidor (`300s`), timeout corto (`4000ms`) y fallo silencioso *offline-first* que conserva la última tasa en PostgreSQL.
- **[Diferencia de zona horaria del servidor vs Venezuela]** → Mitigado usando explícitamente `ZoneId.of("America/Caracas")` para derivar `referenceDate` de `fechaActualizacion` y para evaluar si una tasa `MANUAL` corresponde al día de hoy.
- **[Sobrescritura accidental de tasa manual del ADMIN]** → Mitigado haciendo que `sync-bcv/auto` respete cualquier tasa `MANUAL` vigente de hoy; el `ADMIN` conserva control explícito mediante el botón "Consultar BCV" (`POST /sync-bcv`).
- **[Tests existentes que mockean `BcvRateClient` o `fetch`]** → Mitigado actualizando `ExchangeRateIntegrationTest` y manteniendo compatibilidad en mocks de frontend (`auth-session.test.tsx`, `catalog.test.tsx`) si `sync-bcv/auto` no es stubbeado (falla silenciosamente sin romper vistas).

## Migration Plan

- Sin migraciones de base de datos ni cambios destructivos de esquema.
- En entornos desplegados, si existe `APP_BCV_URL` apuntando al sitio antiguo, actualizarla o eliminarla para tomar el nuevo valor por defecto `https://ve.dolarapi.com/v1/dolares/oficial`.
- Rollback inmediato: basta con revertir la variable `APP_BCV_URL` o el commit del slice sin afectar datos históricos en `exchange_rates`.
