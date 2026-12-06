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
