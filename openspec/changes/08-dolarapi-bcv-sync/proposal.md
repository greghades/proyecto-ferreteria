# Proposal: 08-dolarapi-bcv-sync

## Why

Actualmente la consulta automática de la tasa BCV en el backend apunta por defecto al HTML de `https://www.bcv.org.ve/` (propenso a fallos de scraping/TLS) y el frontend solo lee la tasa almacenada sin solicitar actualización automática al abrir la aplicación ni al consultar la lista de precios. Integrar el endpoint JSON oficial de DolarApi Venezuela (`https://ve.dolarapi.com/v1/dolares/oficial`) y automatizar la sincronización con el backend garantiza que los precios en bolívares estén siempre actualizados, conservando la edición manual del `ADMIN`, el modo *offline-first* y la tasa histórica correspondiente de cada día en los registros.

## What Changes

- **Backend — Integración DolarApi BCV (`exchangerate`):**
  - Cambiar la URL por defecto `app.bcv.url` a `https://ve.dolarapi.com/v1/dolares/oficial` (configurable por variable de entorno `APP_BCV_URL`).
  - Actualizar `HttpBcvRateClient` para consumir el JSON oficial de DolarApi (`promedio` con precisión exacta `BigDecimal` a 4 decimales y `fechaActualizacion` convertida a `referenceDate` en zona horaria `America/Caracas`), manteniendo respaldo JSON/HTML y fallo silencioso offline.
  - Agregar sincronización automática segura e idempotente (`POST /api/exchange-rates/sync-bcv/auto`) accesible a usuarios autenticados (`ADMIN` y `OPERATOR`), con:
    - *Cooldown* configurable en servidor (`app.bcv.auto-sync-cooldown-seconds`, por defecto `300`) para evitar saturar la API externa.
    - Respeto a la tasa `MANUAL` vigente del mismo día (el *auto-sync* no sobrescribe una edición manual hecha hoy por el `ADMIN`; solo el botón explícito `POST /api/exchange-rates/sync-bcv` fuerza volver a BCV).
    - Idempotencia: si DolarApi devuelve exactamente la misma tasa (`rateVesPerUsd`) y `referenceDate` que el último registro `BCV`, no inserta filas duplicadas en `exchange_rates` ni eventos redundantes en `audit_logs`.
- **Frontend — Auto-actualización, Lista de Precios e Históricos:**
  - En `AuthProvider`, disparar automáticamente la sincronización no bloqueante (`syncBcvAuto`) al abrir la aplicación (bootstrap con sesión activa) y al iniciar sesión (`login`), actualizando la tasa global en memoria e invalidando consultas dependientes si cambió.
  - En `/catalogo` (Lista de precios), disparar automáticamente la verificación de tasa al montar la pantalla para asegurar precios VES actualizados al día, y refrescar de inmediato cuando el `ADMIN` edita manualmente o fuerza consulta BCV desde la barra superior.
  - En la barra superior (`AppShell`), asegurar que el modal de edición manual y consulta BCV funcione 100% contra el backend y añadir visualización del **Historial de tasas por día** (`GET /api/exchange-rates/history`), accesible en modo consulta también para `OPERATOR` (sin botones de edición).
  - En los historiales de operaciones (ventas en POS/Dashboard y compras en `/compras`), mostrar de forma clara la tasa histórica del día (`exchangeRateValue`) con la que fue registrada cada operación, garantizando visualmente que cambios posteriores de tasa nunca alteran el histórico.

## Capabilities

### New Capabilities

*(Ninguna — este cambio extiende capacidades existentes del dominio de tasas de cambio y UI.)*

### Modified Capabilities

- `exchange-rates`: Cambiar la fuente oficial por defecto a DolarApi Venezuela (`https://ve.dolarapi.com/v1/dolares/oficial`), extraer `fechaActualizacion` como `referenceDate` en zona horaria `America/Caracas`, añadir sincronización automática idempotente con *cooldown* y respeto a sobrescritura manual del mismo día, preservando el histórico diario inmutable y el fallo silencioso offline.
- `ui-branding-session`: Disparar sincronización automática no bloqueante al abrir la aplicación/iniciar sesión, invalidar cachés de precios al cambiar la tasa desde el backend, exponer el historial diario de tasas en la interfaz y visibilizar la tasa histórica del día en los listados de operaciones.
- `ui-catalog-search`: Disparar verificación automática de tasa al abrir `/catalogo` (lista de precios) y recalcular/refrescar inmediatamente los precios en VES cuando la tasa vigente cambie.

## Impact

- **Backend:** `application.yml`, `AppProperties`, `BcvRateClient`, `HttpBcvRateClient`, `ExchangeRateService`, `ExchangeRateController`, `ExchangeRateIntegrationTest` y tests unitarios de `HttpBcvRateClient`. No requiere migración Flyway nueva (`exchange_rates` ya cuenta con `reference_date`, `source`, `rate_ves_per_usd`, `recorded_at` y `created_by_user_id`).
- **Frontend:** `frontend/src/services/api.ts`, `frontend/src/lib/auth.tsx`, `frontend/src/components/app/AppShell.tsx`, `frontend/src/routes/catalogo.tsx`, `frontend/src/routes/pos.tsx`, `frontend/src/routes/compras.tsx`, y tests (`auth-session.test.tsx`, `catalog.test.tsx`).
- **Backlog:** Añadir slice `08-dolarapi-bcv-sync` en `docs/mvp-backlog.md` al archivar el cambio.
