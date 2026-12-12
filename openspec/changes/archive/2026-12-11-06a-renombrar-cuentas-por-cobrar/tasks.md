# Tareas de Implementación: 06a-renombrar-cuentas-por-cobrar

## 1. Frontend: Etiqueta y títulos de "Cuentas por cobrar"

- [x] 1.1 Verificar en `frontend/src/components/app/AppShell.tsx` que la entrada de navegación para `/cobrar` use `label: "Cuentas por cobrar"`.
- [x] 1.2 Actualizar `frontend/src/routes/cobrar.tsx` reemplazando `x cobrar` por `Cuentas por cobrar` en `meta(...)` y en `<PageHeader title="Cuentas por cobrar" ... />`.
- [x] 1.3 Verificar y actualizar en `frontend/src/routes/pos.tsx` cualquier referencia visible a `x cobrar` para que muestre `Cuentas por cobrar`.
- [x] 1.4 Actualizar/agregar aserción en `frontend/src/test/cobrar.test.tsx` verificando el encabezado `Cuentas por cobrar`, y ejecutar `npx tsc --noEmit`, `npm test -- --run` y `npm run build` sin errores.

## Workflow follow-up

- Al concluir y verificar el build y tests en `apply`, archivar el cambio con OpenSpec (`archive`) y sincronizar `openspec/specs/`.
