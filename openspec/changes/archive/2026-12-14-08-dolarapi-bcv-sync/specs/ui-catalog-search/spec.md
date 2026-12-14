# Spec Delta: ui-catalog-search

## ADDED Requirements

### Requirement: Actualización automática de tasa BCV al abrir la lista de precios
El frontend SHALL disparar de forma automática y no bloqueante la verificación/sincronización de tasa (`POST /api/exchange-rates/sync-bcv/auto`) al abrir la pantalla de Catálogo / Lista de precios (`/catalogo`) y recalcular/refrescar inmediatamente los precios en VES cuando la tasa vigente cambie.

#### Scenario: Apertura de lista de precios con actualización automática de tasa
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) navega a `/catalogo`
- **THEN** la pantalla dispara en segundo plano la sincronización automática de tasa contra el backend; si la tasa vigente cambia, actualiza el estado global y refresca los precios en VES de los productos listados sin bloquear la tabla

#### Scenario: Recálculo inmediato en lista de precios tras edición manual o consulta BCV por ADMIN
- **WHEN** un `ADMIN` modifica la tasa manualmente o ejecuta "Consultar BCV" mientras se encuentra en `/catalogo`
- **THEN** los precios mostrados en VES en la lista de precios se actualizan inmediatamente contra la nueva tasa del backend sin necesidad de recargar la página
