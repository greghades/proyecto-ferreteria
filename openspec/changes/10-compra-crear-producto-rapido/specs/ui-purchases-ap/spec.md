# Spec Delta: ui-purchases-ap

## ADDED Requirements

### Requirement: Alta rápida de producto no registrado desde el formulario de compras
El frontend SHALL permitir al `ADMIN` crear un producto nuevo en el catálogo directamente desde un modal en `/compras` (accesible junto al buscador de productos y desde el estado sin coincidencias) mediante `POST /api/products`, sin recargar la página ni perder los datos ni líneas de la compra en curso, y dejando el producto recién creado seleccionado automáticamente para agregarlo a la compra.

#### Scenario: Crear un producto nuevo desde /compras sin perder la compra en curso
- **WHEN** un `ADMIN` tiene una compra en progreso en `/compras` (con proveedor seleccionado y al menos una línea agregada), busca un producto inexistente (ej. `"Brocha 3 pulgadas"`), hace clic en `"Nuevo producto"`, completa los datos mínimos y guarda el modal
- **THEN** el frontend invoca `POST /api/products`, conserva intactos el proveedor, moneda, condición y líneas previas de la compra, cierra el modal, refresca el buscador y deja el producto recién creado preseleccionado en la línea actual listo para ingresar cantidad y agregarlo

#### Scenario: Creación rápida con código vacío (autogeneración) y validación de decimales en stock mínimo
- **WHEN** el `ADMIN` abre el modal de alta rápida de producto desde `/compras`, deja el código vacío, selecciona una unidad base con `allowsFraction = false` e intenta ingresar un `minimumStock` decimal (ej. `1.5`)
- **THEN** el modal rechaza el stock mínimo decimal antes de enviar; al corregir a un entero válido y guardar, el backend autogenera el código `INT-XXXX` y el producto queda disponible de inmediato en la compra
