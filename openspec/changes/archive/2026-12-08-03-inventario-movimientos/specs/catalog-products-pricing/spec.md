# Spec Delta: catalog-products-pricing

## MODIFIED Requirements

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
