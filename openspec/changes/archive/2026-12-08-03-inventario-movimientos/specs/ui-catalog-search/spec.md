# Spec Delta: ui-catalog-search

## ADDED Requirements

### Requirement: Visualización de existencias reales y filtro de stock bajo en catálogo
El frontend SHALL mostrar en `/catalogo` la columna `Existencia` en unidad base para todos los usuarios autenticados (`ADMIN` y `OPERATOR`) con semáforo semántico (`0` en rojo peligro, `0 < currentStock <= minimumStock` en ámbar advertencia, `> minimumStock` en verde éxito) y un botón de filtro rápido `"Stock bajo"`.

#### Scenario: Consulta de existencias y alertas visuales en mostrador por OPERATOR o ADMIN
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) visualiza la tabla de `/catalogo`
- **THEN** cada fila muestra la cantidad actual y abreviatura de unidad base (`currentStock` + `baseUnitAbbreviation`) resaltando en rojo los productos agotados (`0`), en ámbar los productos con stock bajo (`<= minimumStock`) y en verde los productos con stock saludable

#### Scenario: Activación del filtro rápido de Stock bajo en catálogo
- **WHEN** el usuario activa el botón `"Stock bajo"` en `/catalogo`
- **THEN** la pantalla solicita `GET /api/products?lowStock=true` (combinable con búsqueda y categoría) y muestra únicamente los productos en o por debajo de su stock mínimo
