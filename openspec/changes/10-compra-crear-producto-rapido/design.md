# Design: 10-compra-crear-producto-rapido

## Context

La ruta `/compras` (`frontend/src/routes/compras.tsx`) ya es exclusiva de `ADMIN` (`<AdminOnly>`) y consume `fetchProducts` para poblar el buscador de productos al agregar líneas de compra. El backend ya expone `GET /api/categories`, `GET /api/units` y `POST /api/products` con autogeneración de código (`INT-XXXX`), margen por defecto 40%, precio pendiente si costo/precio es 0, validación de `allowsFraction` y auditoría en `audit_logs`. Ver `proposal.md` para la motivación y `specs/ui-purchases-ap/spec.md` para el contrato de comportamiento.

## Goals / Non-Goals

**Goals:**
- Permitir crear un producto nuevo sin salir de `/compras` ni perder ningún campo o línea del formulario de compra en curso.
- Prellenar el nombre del producto nuevo con el término escrito en el buscador (`prodSearch`) cuando el usuario hace clic en `"+ Nuevo producto"` desde el estado sin resultados.
- Preseleccionar inmediatamente el `ProductDto` devuelto por `POST /api/products` en el selector de línea de compra (`selectedProduct`, `prodSearch`, `selectedUnitId = ""` y `lineCost` sugerido en la moneda de la compra).
- Respetar las reglas de `allowsFraction` en el campo `minimumStock` del modal (compatible con el cambio `09-unidades-decimales-estrictos`).

**Non-Goals:**
- No se crean endpoints nuevos ni migraciones de base de datos.
- No se agrega el producto automáticamente al arreglo `lines` sin que el `ADMIN` indique la cantidad y costo de compra (se deja preseleccionado en los inputs de la línea actual para que confirme cantidad/costo y pulse `"Agregar"`).
- No se gestionan categorías, unidades ni presentaciones (`product_units`) dentro de este modal rápido (eso permanece en `/catalogo`).

## Decisions

1. **Modal autocontenido `QuickCreateProductDialog` en `/compras` (o componente reutilizable):**
   - *Decisión:* Agregar `QuickCreateProductDialog` dentro de `frontend/src/routes/compras.tsx` (o componente dedicado) que cargue `fetchCategories` y `fetchUnits` solo cuando esté abierto (`enabled: open`), permitiendo crear el producto con `createProduct(payload)`.
   - *Por qué preseleccionar en la línea actual en lugar de insertar directo en `lines`:* En una compra, el `ADMIN` todavía necesita ingresar la cantidad comprada y confirmar el costo unitario de la factura del proveedor; dejarlo preseleccionado en `selectedProduct` (con `lineCost` prellenado si se ingresó costo USD en el modal) evita líneas con cantidad `1` errónea y permite agregarlo con un solo clic.
   - *Preservación del estado de compra:* Todo el estado de la compra (`supplierId`, `supplierReference`, `currency`, `paymentCondition`, `dueDate`, `updateCatalogCost`, `lines`) vive en el componente padre `Compras` y no se resetea al abrir o cerrar el modal.

2. **Reutilización total de validaciones del backend:**
   - *Decisión:* Si el código queda vacío, enviar `code: null` para que el backend autogenere `INT-XXXX`. Validar en UI `name` obligatorio, `categoryId` y `baseUnitId` válidos, `minimumStock >= 0` (entero cuando `!baseUnit.allowsFraction`), y mostrar `ApiError.message` en `toast.error` ante `409 Conflict` (código duplicado) o `400 Bad Request`.

## Risks / Trade-offs

- **[Usuario escribe un código existente por error]** → El backend responde `409 Conflict` y el modal permanece abierto mostrando el error para corregirlo sin perder los datos del modal ni de la compra.
- **[Caché de productos desactualizada]** → Al completarse `createProduct`, se invalidan `["purchase-products"]` y `["catalog-products"]`, y se asigna directamente el `ProductDto` retornado por el backend a `selectedProduct` sin esperar al refetch.
