# Delta Spec: ui-catalog-search

## MODIFIED Requirements

### Requirement: Pantalla de catálogo conectada a la API real y buscador rápido de mostrador
El frontend SHALL conectar `/catalogo` a los endpoints reales de catálogo (`/api/products`, `/api/categories`, `/api/units`) sin usar datos simulados, permitiendo buscar en tiempo real por código o nombre, filtrar por categoría o estado `"Precio pendiente"`, mostrando siempre `Precio USD` y `Precio VES` calculados sobre el precio regular fijado (`salePrice`) y mostrando la oferta en divisas en una columna dedicada (`Oferta USD`).

#### Scenario: Visualización de badges de Precio pendiente y Oferta $ con columna dedicada
- **WHEN** un producto devuelto por la API tiene `pricePending = true`
- **THEN** la fila muestra un badge ámbar `"Precio pendiente"` sin romper el formato de la tabla
- **WHEN** un producto tiene `offerPriceUsd` configurado (ej. `salePrice = 16.90`, `offerPriceUsd = 15.00` y tasa `60.00`)
- **THEN** la columna `Precio USD` muestra `$16.90` sin tachado ni reemplazo
- **AND** la columna `Precio VES` muestra `Bs. 1.014,00` (`salePrice × tasa`, nunca calculado sobre `offerPriceUsd`)
- **AND** la columna `Oferta USD` muestra `$15.00` (y `—` en productos sin oferta), acompañada del badge `"Oferta $"` en el nombre
