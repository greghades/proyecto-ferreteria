# Diseño Técnico: 06a-renombrar-cuentas-por-cobrar

## 1. Alcance
Cambio puramente de etiqueta/copy en frontend sin modificar rutas (`/cobrar`), endpoints ni esquema de base de datos.

## 2. Archivos Afectados
1. `frontend/src/components/app/AppShell.tsx`:
   - Entrada en `nav`: `{ to: "/cobrar", label: "Cuentas por cobrar", icon: CreditCard, admin: false }`.
2. `frontend/src/routes/cobrar.tsx`:
   - `head: () => meta("Cuentas por cobrar", "Cuentas por cobrar en moneda única y gestión de clientes.")`
   - `<PageHeader title="Cuentas por cobrar" ... />`
3. `frontend/src/routes/pos.tsx`:
   - Texto informativo en modo crédito alineado a `"Cuentas por cobrar"`.
4. `frontend/src/test/cobrar.test.tsx`:
   - Verificar que el título `"Cuentas por cobrar"` se renderiza correctamente.
