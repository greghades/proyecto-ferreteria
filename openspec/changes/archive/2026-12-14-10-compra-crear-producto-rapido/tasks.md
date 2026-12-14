# Tareas de Implementación: 10-compra-crear-producto-rapido

> Sin migración Flyway ni cambios de backend (reutiliza `GET /api/categories`, `GET /api/units` y `POST /api/products` existentes).

## 1. Frontend: Modal de Alta Rápida de Producto en `/compras` y Tests

- [x] 1.1 Implementar el modal `QuickCreateProductDialog` en `frontend/src/routes/compras.tsx` conectado a `fetchCategories`, `fetchUnits` y `createProduct` (`POST /api/products`), con código opcional (autogenera `INT-XXXX`), nombre obligatorio (prellenado desde el texto buscado), categoría, unidad base (indicando `Solo enteros` / `Permite decimales`), costo USD opcional, margen % (default `40`), precio venta USD opcional, oferta USD opcional y stock mínimo (validando enteros cuando `baseUnit.allowsFraction === false`).
- [x] 1.2 Agregar el acceso `"+ Nuevo producto"` junto al buscador de productos y en el estado vacío `"Sin coincidencias"` del formulario de compras en `frontend/src/routes/compras.tsx`; al guardar exitosamente, invalidar `["purchase-products"]` y `["catalog-products"]`, conservar intactos todos los datos y líneas de la compra en curso, y dejar el producto recién creado preseleccionado en la línea actual (`selectedProduct`, `prodSearch`, `lineCost` en la moneda de la compra).
- [x] 1.3 Agregar pruebas en `frontend/src/test/compras.test.tsx` cubriendo: creación de un producto nuevo desde `/compras` con proveedor y una línea ya agregada, verificación de que no se pierden los datos previos de la compra, validación de `minimumStock` entero en unidad no fraccionable, y adición inmediata del producto creado a la compra; ejecutar `cd frontend && npx tsc --noEmit && npm test -- --run && npm run build` sin errores.

## Workflow follow-up

- Al concluir y verificar el build y pruebas de frontend en la fase `apply`, archivar el cambio `10-compra-crear-producto-rapido` con OpenSpec, sincronizar `openspec/specs/` y registrar el slice en `docs/mvp-backlog.md`.
