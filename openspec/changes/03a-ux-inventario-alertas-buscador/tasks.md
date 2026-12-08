# Tareas de Implementación: 03a-ux-inventario-alertas-buscador

> Nota: Este cambio es exclusivamente de experiencia de usuario en `frontend/src/routes/inventario.tsx` (sin cambios en migraciones Flyway ni en endpoints de backend).

## 1. Frontend: Panel Desplegable de Alertas y Buscador de Productos en `/inventario`

- [x] 1.1 Refactorizar el panel *"Alertas de stock bajo y agotados"* en `frontend/src/routes/inventario.tsx` usando `Collapsible` (`@/components/ui/collapsible`): colapsado por defecto con barra compacta de contadores (`agotados` en rojo y `stock bajo` en ámbar + botón `Ver alertas` / `Ocultar alertas`), y al desplegarse mostrar filtros rápidos (`Todos`, `Stock bajo`, `Agotados`), buscador interno por código/nombre, contenedor con altura máxima y scroll interno (`max-h-60 overflow-y-auto` con límite progresivo `"Mostrar más"` si supera 100 ítems) y selección directa hacia el formulario de movimientos.
- [x] 1.2 Reemplazar el `<select>` nativo de productos en el formulario *"Registrar movimiento manual"* de `frontend/src/routes/inventario.tsx` por una caja de texto y búsqueda instantánea por código o nombre (con icono `Search`, lista acotada de coincidencias priorizando código exacto/prefijo y mostrando `StockBadge`, selección con clic o `Enter`, foco automático en `Cantidad` y tarjeta resumen del producto seleccionado con botón `"Cambiar"`).

## 2. Pruebas Automatizadas y Verificación de Build

- [x] 2.1 Actualizar `frontend/src/test/inventory.test.tsx` cubriendo: estado colapsado inicial de las alertas, despliegue y filtrado (`Stock bajo` vs `Agotados` y texto) con preselección de producto al hacer clic en una alerta, búsqueda/selección/cambio de producto mediante la nueva caja de texto del formulario, validaciones preventivas (`allowsFraction`, stock negativo) y registro exitoso de movimiento manual; verificar que `npx tsc --noEmit`, `npm test` y `npm run build` en `frontend/` pasen sin errores.

## Workflow follow-up

- Al concluir y verificar todas las pruebas y el build de frontend en la fase `apply`, archivar el cambio con OpenSpec (`archive`) y sincronizar `openspec/specs/ui-inventory-kardex/spec.md`.
