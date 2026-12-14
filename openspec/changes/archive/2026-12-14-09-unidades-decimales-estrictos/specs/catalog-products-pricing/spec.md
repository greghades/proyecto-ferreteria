# Spec Delta: catalog-products-pricing

## MODIFIED Requirements

### Requirement: Presentaciones por producto (product_units)
El sistema SHALL permitir al `ADMIN` configurar conversiones fijas (`product_units`) por producto hacia su unidad base con factor positivo y control de fraccionamiento (`allows_fraction`) estrictamente congruente con la unidad asociada (`units.allows_fraction`).

#### Scenario: Agregar presentación válida a un producto
- **WHEN** un `ADMIN` envía `POST /api/products/{id}/units` con `unitId`, `conversionFactorToBase = 100.0000`, `canPurchase = true`, `canSell = true`
- **THEN** el backend persiste la presentación y responde `201 Created` con la lista actualizada de presentaciones

#### Scenario: Rechazo de factor <= 0 o unidad duplicada en el mismo producto
- **WHEN** un `ADMIN` envía `conversionFactorToBase <= 0`
- **THEN** el backend responde `400 Bad Request`
- **WHEN** un `ADMIN` intenta agregar dos veces el mismo `unitId` al mismo producto
- **THEN** el backend responde `409 Conflict`

#### Scenario: Rechazo de decimales en presentación cuya unidad es solo entera
- **WHEN** un `ADMIN` envía `POST /api/products/{id}/units` o `PUT /api/products/{id}/units/{productUnitId}` con `allowsFraction = true` sobre una unidad cuya configuración en `units` tiene `allowsFraction = false` (ej. `Galón`, `Caja`, `Unidad`)
- **THEN** el backend rechaza la solicitud con `400 Bad Request` indicando que la unidad no admite fracciones

## ADDED Requirements

### Requirement: Validación estricta de decimales en stock mínimo del producto
El sistema SHALL validar `minimumStock` al crear o editar un producto (`POST /api/products`, `PUT /api/products/{id}`) contra `baseUnit.allowsFraction`, rechazando valores con parte decimal cuando la unidad base sea solo entera.

#### Scenario: Rechazo de stock mínimo decimal en unidad base solo entera
- **WHEN** un `ADMIN` intenta crear o actualizar un producto con unidad base `Galón (GAL)` o `Unidad (UND)` (`allowsFraction = false`) y envía `minimumStock = 1.5`
- **THEN** el backend responde `400 Bad Request` y no guarda el producto

#### Scenario: Aceptación de stock mínimo decimal en unidad base fraccionable
- **WHEN** un `ADMIN` crea o actualiza un producto con unidad base `Metro (m)`, `Kilogramo (kg)` o `Litro (L)` (`allowsFraction = true`) y envía `minimumStock = 2.5`
- **THEN** el backend persiste `minimumStock = 2.5000` y responde `201 Created` o `200 OK`
