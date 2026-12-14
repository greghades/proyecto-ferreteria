# Spec Delta: ui-catalog-search

## ADDED Requirements

### Requirement: Control congruente de decimales por unidad en formularios de catálogo
El frontend SHALL mostrar claramente en `/catalogo` si cada unidad de medida admite decimales (`Permite decimales`) o es entera (`Solo enteros`), restringir el campo de stock mínimo del producto según `baseUnit.allowsFraction` y deshabilitar la casilla de decimales en presentaciones (`product_units`) cuando la unidad seleccionada sea solo entera.

#### Scenario: Visualización explícita de tipo de unidad en Categorías / Unidades
- **WHEN** un `ADMIN` abre el modal `"Categorías / Unidades"` en `/catalogo`
- **THEN** cada unidad listada muestra de forma explícita si es `"Solo enteros"` o `"Permite decimales"`, permitiendo activar o desactivar esa bandera al crear o editar una unidad

#### Scenario: Restricción de decimales en stock mínimo y presentaciones de unidades enteras
- **WHEN** un `ADMIN` selecciona una unidad con `allowsFraction = false` (ej. `Galón` o `Unidad`) en el formulario de producto o en el modal de presentaciones
- **THEN** el campo de stock mínimo exige valores enteros (`step="1"` y rechazo de decimales antes de guardar) y en presentaciones la casilla `"Permite decimales"` permanece desmarcada y deshabilitada
