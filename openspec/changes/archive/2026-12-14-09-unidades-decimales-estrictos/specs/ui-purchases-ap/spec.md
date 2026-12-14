# Spec Delta: ui-purchases-ap

## ADDED Requirements

### Requirement: Validación estricta de decimales por unidad en líneas de compra
El frontend SHALL validar las cantidades de cada línea en el formulario de compras (`/compras`) contra `allowsFraction` de la unidad base o presentación seleccionada, ajustando los controles numéricos a enteros (`step="1"`) y bloqueando el envío con un mensaje claro cuando se ingresen decimales en una unidad no fraccionable.

#### Scenario: Bloqueo de cantidad decimal en compra de unidad solo entera
- **WHEN** un `ADMIN` agrega en `/compras` un producto cuya unidad seleccionada tiene `allowsFraction = false` (ej. `Galón` o `Unidad`) e intenta ingresar una cantidad con decimales (ej. `1.37`)
- **THEN** el input numérico opera con paso entero (`step="1"`), muestra indicación de solo enteros y bloquea el registro/confirmación con un mensaje de error claro sin enviar una cantidad inválida al backend
