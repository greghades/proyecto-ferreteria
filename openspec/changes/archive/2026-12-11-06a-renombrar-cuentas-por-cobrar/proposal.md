# Propuesta: 06a-renombrar-cuentas-por-cobrar (Renombrar sección "x cobrar" a "Cuentas por cobrar")

## Por qué
En el slice `06-clientes-cxc` la sección de Cuentas por Cobrar se etiquetó inicialmente como `x cobrar` en el título de página (`/cobrar`), metadata `<head>` y referencias de interfaz. Para mayor claridad y consistencia con el resto del menú lateral (`Punto de venta`, `Catálogo y precios`, `Compras y proveedores`), el nombre visible de la sección debe ser **Cuentas por cobrar**.

## Qué cambia
1. **Navegación (`frontend/src/components/app/AppShell.tsx`):** Confirmar/mantener la etiqueta del enlace `/cobrar` como `Cuentas por cobrar` (actualmente ya ajustada en working tree).
2. **Página `/cobrar` (`frontend/src/routes/cobrar.tsx`):** Actualizar `meta("Cuentas por cobrar", ...)` y `PageHeader title="Cuentas por cobrar"` para reemplazar `x cobrar`.
3. **Referencias en POS (`frontend/src/routes/pos.tsx`):** Verificar y alinear cualquier texto informativo que mencione `x cobrar` para que diga `Cuentas por cobrar`.
4. **Tests y verificación (`frontend/src/test/app-routing.test.tsx`, `frontend/src/test/cobrar.test.tsx`):** Validar que el enlace lateral y el encabezado rendericen `Cuentas por cobrar` y que `tsc --noEmit`, `npm test` y `npm run build` pasen sin errores.

## Capacidades (Specs)

### Modified Capabilities
- `ui-customers-ar`: Actualiza la etiqueta visible de navegación, título de página y metadata de `/cobrar` de `x cobrar` a `Cuentas por cobrar`.

## Fuera de Alcance
- Cambios de ruta URL (`/cobrar` se mantiene igual para no romper enlaces ni bookmarks).
- Cambios en backend, base de datos o reglas de negocio de Cuentas por Cobrar.

## Impacto
- **Frontend:** `frontend/src/components/app/AppShell.tsx`, `frontend/src/routes/cobrar.tsx`, `frontend/src/routes/pos.tsx` y tests asociados.
- **Backend / DB:** Sin impacto.
