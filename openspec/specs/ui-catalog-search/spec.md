# ui-catalog-search Specification

## Purpose
Define los requisitos de la pantalla de Catálogo (`/catalogo`) conectada a la API real para buscador rápido de mostrador, visualización de precios USD/VES, badges de estado, gestión de productos/presentaciones/maestros para `ADMIN` y vista segura para `OPERATOR`.

## Requirements

### Requirement: Pantalla de catálogo conectada a la API real y buscador rápido de mostrador
El frontend SHALL conectar `/catalogo` a los endpoints reales de catálogo (`/api/products`, `/api/categories`, `/api/units`) sin usar datos simulados, permitiendo buscar en tiempo real por código o nombre y filtrar por categoría o estado `"Precio pendiente"`.

#### Scenario: Búsqueda rápida de mostrador por código o nombre
- **WHEN** el usuario escribe un término (código o parte del nombre) o selecciona una categoría en `/catalogo`
- **THEN** la pantalla consulta `GET /api/products` con los filtros aplicados y muestra los precios actualizados en USD y VES multiplicados por la tasa vigente en la barra superior

#### Scenario: Visualización de badges de Precio pendiente y Oferta $
- **WHEN** un producto devuelto por la API tiene `pricePending = true`
- **THEN** la fila muestra un badge ámbar `"Precio pendiente"` sin romper el formato de la tabla
- **WHEN** un producto tiene `offerPriceUsd` configurado
- **THEN** la fila muestra el precio regular y el indicador de oferta en divisas (`Oferta $`)

### Requirement: Separación estricta de UI entre ADMIN y OPERATOR en catálogo
El frontend SHALL ocultar completamente las columnas de costo/margen y los botones de creación, edición o gestión de maestros cuando el usuario autenticado tenga rol `OPERATOR`.

#### Scenario: Vista de solo consulta para OPERATOR
- **WHEN** un usuario autenticado con rol `OPERATOR` accede a `/catalogo`
- **THEN** el DOM no contiene columnas ni celdas de costo o margen, ni botones `"Nuevo producto"`, `"Editar"`, `"Categorías / Unidades"` ni controles de presentaciones

#### Scenario: Gestión completa de producto, presentaciones y maestros para ADMIN
- **WHEN** un usuario autenticado con rol `ADMIN` abre el modal de producto en `/catalogo`
- **THEN** puede dejar el código vacío para autogenerarlo o escribir uno manual, ingresar costo en USD (6 decimales), margen % (default `40`), sobrescribir manualmente el precio de venta viendo el margen efectivo, configurar `offerPriceUsd`, gestionar presentaciones (`product_units`) y no visualiza ningún campo de `"Stock inicial"` (reservado al Slice 3)

### Requirement: Visualización de existencias reales y filtro de stock bajo en catálogo
El frontend SHALL mostrar en `/catalogo` la columna `Existencia` en unidad base para todos los usuarios autenticados (`ADMIN` y `OPERATOR`) con semáforo semántico (`0` en rojo peligro, `0 < currentStock <= minimumStock` en ámbar advertencia, `> minimumStock` en verde éxito) y un botón de filtro rápido `"Stock bajo"`.

#### Scenario: Consulta de existencias y alertas visuales en mostrador por OPERATOR o ADMIN
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) visualiza la tabla de `/catalogo`
- **THEN** cada fila muestra la cantidad actual y abreviatura de unidad base (`currentStock` + `baseUnitAbbreviation`) resaltando en rojo los productos agotados (`0`), en ámbar los productos con stock bajo (`<= minimumStock`) y en verde los productos con stock saludable

#### Scenario: Activación del filtro rápido de Stock bajo en catálogo
- **WHEN** el usuario activa el botón `"Stock bajo"` en `/catalogo`
- **THEN** la pantalla solicita `GET /api/products?lowStock=true` (combinable con búsqueda y categoría) y muestra únicamente los productos en o por debajo de su stock mínimo
