# catalog-products-pricing Specification

## Purpose
Define los requisitos de gestión de productos (`products`), códigos manuales o autogenerados (`INT-XXXX`), cálculo exacto con `BigDecimal` (costo a 6 decimales, margen default 40%, precio manual sin sobrescribir margen, `offer_price_usd`, estado `"Precio pendiente"`), presentaciones (`product_units`), buscador rápido, auditoría y ocultamiento estricto de costos/márgenes al `OPERATOR`.

## Requirements

### Requirement: Creación de productos con código manual o autogenerado
El sistema SHALL exigir un código único (`products.code`) por producto, aceptando código manual de fabricante o autogenerando un código interno secuencial (`INT-0001`, `INT-0002`, ...) cuando el campo se envíe vacío o nulo.

#### Scenario: Alta de producto con código manual único
- **WHEN** un `ADMIN` envía `POST /api/products` con `code: "ALGX800"`, `name`, `categoryId` y `baseUnitId` válidos
- **THEN** el backend guarda el producto con `code = "ALGX800"`, registra el alta en `audit_logs` y responde `201 Created`

#### Scenario: Alta de producto sin código (autogeneración)
- **WHEN** un `ADMIN` envía `POST /api/products` con `code` nulo o vacío
- **THEN** el backend autogenera un código interno único con prefijo `INT-` (ej. `INT-0001`), guarda el producto y responde `201 Created`

#### Scenario: Rechazo de código duplicado
- **WHEN** un `ADMIN` intenta crear o actualizar un producto usando un `code` que ya pertenece a otro producto
- **THEN** el backend responde `409 Conflict` y no guarda cambios

### Requirement: Costos a 6 decimales, margen predeterminado del 40%, precio manual y precio oferta USD
El sistema SHALL calcular y almacenar costos y precios usando `BigDecimal` (`NUMERIC(16,6)` para costo base, `NUMERIC(8,4)` para margen %, `NUMERIC(14,4)` para precios), aplicando margen predeterminado `40.0000` %, soportando precio manual sin sobrescribir `markup_pct`, marcando `"Precio pendiente"` cuando `sale_price == 0` y permitiendo `offer_price_usd` opcional.

#### Scenario: Cálculo automático de precio con costo 6 decimales y margen por defecto 40%
- **WHEN** un `ADMIN` crea un producto con `referenceUnitCostBaseUsd = 1.234567`, sin enviar `markupPct` ni `salePrice`
- **THEN** el backend asigna `markupPct = 40.0000`, calcula `salePrice = 1.7284` (`1.234567 * 1.40` redondeado a 4 decimales), `pricePending = false` y devuelve `salePriceVes` calculado con la tasa vigente

#### Scenario: Precio de venta manual sin sobrescribir el margen configurado
- **WHEN** un `ADMIN` guarda un producto con `referenceUnitCostBaseUsd = 10.000000`, `markupPct = 40.0000` y `salePrice = 15.0000` explícito
- **THEN** el backend conserva `markupPct = 40.0000`, guarda `salePrice = 15.0000`, calcula `effectiveMarkupPct = 50.0000` en la respuesta de `ADMIN` y audita el cambio en `audit_logs`

#### Scenario: Producto en estado "Precio pendiente"
- **WHEN** un `ADMIN` crea un producto con costo `0` y sin `salePrice` (o con `salePrice = 0`)
- **THEN** el backend guarda `salePrice = 0.0000` y expone `pricePending = true`

#### Scenario: Configuración opcional de precio oferta en divisas
- **WHEN** un `ADMIN` envía `offerPriceUsd > 0` (ej. `1.5000`)
- **THEN** el backend almacena `offerPriceUsd = 1.5000` y calcula `offerPriceVes` con la tasa vigente; si `offerPriceUsd <= 0` responde `400 Bad Request`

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

### Requirement: Validación estricta de decimales en stock mínimo del producto
El sistema SHALL validar `minimumStock` al crear o editar un producto (`POST /api/products`, `PUT /api/products/{id}`) contra `baseUnit.allowsFraction`, rechazando valores con parte decimal cuando la unidad base sea solo entera.

#### Scenario: Rechazo de stock mínimo decimal en unidad base solo entera
- **WHEN** un `ADMIN` intenta crear o actualizar un producto con unidad base `Galón (GAL)` o `Unidad (UND)` (`allowsFraction = false`) y envía `minimumStock = 1.5`
- **THEN** el backend responde `400 Bad Request` y no guarda el producto

#### Scenario: Aceptación de stock mínimo decimal en unidad base fraccionable
- **WHEN** un `ADMIN` crea o actualiza un producto con unidad base `Metro (m)`, `Kilogramo (kg)` o `Litro (L)` (`allowsFraction = true`) y envía `minimumStock = 2.5`
- **THEN** el backend persiste `minimumStock = 2.5000` y responde `201 Created` o `200 OK`

### Requirement: Buscador rápido, RBAC estricto y ocultamiento de costos al OPERATOR
El sistema SHALL proveer búsqueda por código o nombre y filtros de catálogo (incluyendo filtro opcional de stock bajo) con existencias actuales en unidad base para todos los usuarios autenticados, garantizando en el backend que el rol `OPERATOR` nunca reciba costos ni márgenes ni pueda modificar el catálogo.

#### Scenario: Búsqueda rápida de mostrador y lectura segura para OPERATOR
- **WHEN** un `OPERATOR` consulta `GET /api/products?q=cable` o `GET /api/products/{id}`
- **THEN** el backend responde `200 OK` con los productos coincidentes (incluyendo `salePrice`, `salePriceVes`, `offerPriceUsd`, `pricePending`, `units`, `minimumStock`, `currentStock` y `lowStock`), pero **omite o devuelve `null` en `referenceUnitCostBaseUsd`, `markupPct` y `effectiveMarkupPct`**

#### Scenario: Filtrado de productos con stock bajo en catálogo
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) consulta `GET /api/products?lowStock=true`
- **THEN** el backend responde `200 OK` devolviendo únicamente los productos activos cuya existencia actual cumple `currentStock <= minimumStock`

#### Scenario: Bloqueo de escritura a OPERATOR en catálogo
- **WHEN** un `OPERATOR` intenta invocar `POST`, `PUT`, `PATCH` o `DELETE` sobre `/api/products` o `/api/products/{id}/units`
- **THEN** el backend responde `403 Forbidden` y registra cero modificaciones
