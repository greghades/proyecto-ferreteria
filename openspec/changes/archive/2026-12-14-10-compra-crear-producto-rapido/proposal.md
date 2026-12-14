# Proposal: 10-compra-crear-producto-rapido

## Why

Al registrar una compra a proveedor en `/compras`, si el administrador necesita incluir un producto que aún no existe en el catálogo, actualmente debe abandonar la pantalla, ir a `/catalogo` para crearlo y volver a llenar toda la compra desde cero. Permitir el alta rápida de un producto directamente desde el formulario de compras elimina esa fricción sin perder el proveedor, la condición de pago, la moneda ni las líneas ya agregadas.

## What Changes

- **Frontend (`/compras` — `frontend/src/routes/compras.tsx`):**
  - Añadir botón **"+ Nuevo producto"** junto al buscador de productos de la compra y dentro del estado vacío `"Sin coincidencias"` del desplegable (prellenando el nombre con el texto buscado).
  - Abrir un modal de **Alta rápida de producto** (reutilizando los endpoints reales `GET /api/categories`, `GET /api/units` y `POST /api/products`, exclusivos de `ADMIN`) con los campos esenciales:
    - Código (opcional — autogenera `INT-XXXX` si se deja vacío).
    - Nombre del producto (obligatorio).
    - Categoría y Unidad base (indicando si es `Solo enteros` o `Permite decimales`).
    - Costo de referencia USD (opcional, por defecto `0`), Margen % (por defecto `40%`), Precio de venta USD (opcional; si queda en `0` se crea como `"Precio pendiente"`), Precio oferta USD (opcional) y Stock mínimo (respetando `allowsFraction` de la unidad base).
  - Al guardar exitosamente el producto:
    - Mantener intacto todo el estado de la compra en curso (proveedor, referencia, moneda, condición, fecha de vencimiento y líneas ya agregadas).
    - Invalidar la caché de catálogo (`["catalog-products"]`, `["purchase-products"]`).
    - Seleccionar automáticamente el producto recién creado en el formulario de línea de la compra (prellenando el costo unitario en la moneda de la compra si se indicó costo > 0) para que el administrador solo ingrese la cantidad y presione **"Agregar"**.
- **Backend:** Sin cambios de API ni migraciones necesarias; reutiliza íntegramente `POST /api/products`, `GET /api/categories` y `GET /api/units` con sus validaciones `BigDecimal`, auditoría `audit_logs` y RBAC `ADMIN`.

## Capabilities

### New Capabilities

*(Ninguna — amplía la pantalla existente de Compras y Cuentas por Pagar.)*

### Modified Capabilities

- `ui-purchases-ap`: Agregar flujo de alta rápida de producto no registrado directamente desde el buscador de productos en `/compras`, preservando el estado completo de la compra en curso y preseleccionando el producto recién creado para agregarlo de inmediato.

## Impact

- **Frontend:** `frontend/src/routes/compras.tsx` y tests en `frontend/src/test/compras.test.tsx`.
- **Backend:** Ningún cambio requerido (consume endpoints existentes de catálogo con auditoría y validaciones activas).
