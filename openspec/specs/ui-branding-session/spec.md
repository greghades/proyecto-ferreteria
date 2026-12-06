# ui-branding-session Specification

## Purpose
Define la identidad visual oficial de Ferretería V&M en el frontend, la autenticación real mediante JWT (reemplazando el selector de rol de prueba) y la visualización/edición de la tasa de cambio USD/VES en la barra superior según el rol autenticado.

## Requirements

### Requirement: Identidad visual de Ferretería V&M
El frontend SHALL aplicar la identidad visual oficial de **Ferretería V&M** (eslogan *"Construimos tus sueños"*, paleta Naranja V&M / Gris Carbón / Blanco hueso en tokens CSS `oklch`, título del navegador `Ferretería V&M — Gestión y POS` y referencia a `/logo-vm.png` en Login y Sidebar).

#### Scenario: Carga de identidad visual en la aplicación
- **WHEN** el usuario abre la pantalla de Login o cualquier vista autenticada del panel
- **THEN** la interfaz muestra la marca **Ferretería V&M**, el eslogan *"Construimos tus sueños"*, el logo `/logo-vm.png` (con respaldo visual si el archivo aún no está presente) y los colores Naranja V&M para acciones primarias y Gris Carbón para la barra lateral

### Requirement: Pantalla de Login real y eliminación del selector de rol de prueba
El frontend SHALL exigir autenticación real contra `POST /api/auth/login` mediante la pantalla `/login`, eliminar el selector manual de rol de prueba en la barra superior y mostrar la sesión activa según el rol devuelto por el backend.

#### Scenario: Usuario no autenticado intenta acceder a una ruta protegida
- **WHEN** un usuario sin token JWT válido navega a `/`, `/catalogo`, `/pos`, `/inventario`, `/importar` o `/compras`
- **THEN** la aplicación lo redirige a `/login` sin mostrar el menú lateral ni datos internos

#### Scenario: Inicio de sesión exitoso desde la pantalla de Login
- **WHEN** el usuario ingresa credenciales válidas en `/login` y envía el formulario
- **THEN** el frontend almacena el JWT, carga el perfil autenticado, oculta cualquier selector de rol de prueba y redirige al módulo inicial correspondiente (`/` para `ADMIN`, `/catalogo` o `/pos` para `OPERATOR`)

#### Scenario: Visualización de sesión y cierre de sesión en la barra superior
- **WHEN** un usuario está autenticado en el `AppShell`
- **THEN** la barra superior muestra el nombre y rol real del usuario (`Administrador` u `Operador`) junto a un botón "Cerrar sesión" que limpia el token y redirige a `/login`, y no existe ningún botón para cambiar de rol manualmente

#### Scenario: Expiración o rechazo de token (401)
- **WHEN** una llamada a la API a través de `frontend/src/services/api.ts` recibe `401 Unauthorized`
- **THEN** el cliente limpia la sesión local y redirige al usuario a `/login`

### Requirement: Indicador y editor real de tasa de cambio USD/VES en barra superior
El frontend SHALL mostrar la tasa de cambio vigente obtenida desde `GET /api/exchange-rates/current` en la barra superior y habilitar la edición manual y sincronización BCV exclusivamente para usuarios con rol `ADMIN`.

#### Scenario: Visualización de tasa para OPERATOR
- **WHEN** un usuario con rol `OPERATOR` inicia sesión
- **THEN** la barra superior muestra la tasa USD → VES actual (con su fuente `BCV` o `MANUAL`) en modo solo lectura y NO renderiza el botón de editar tasa ni el botón de consultar BCV

#### Scenario: Actualización manual de tasa por ADMIN
- **WHEN** un usuario con rol `ADMIN` abre el modal de tasa en la barra superior, ingresa un valor válido y presiona guardar
- **THEN** el frontend invoca `POST /api/exchange-rates/manual`, actualiza la tasa global mostrada en la barra superior y en el estado de la app, y muestra una notificación de confirmación

#### Scenario: Consulta BCV offline desde el modal de tasa por ADMIN
- **WHEN** un usuario con rol `ADMIN` presiona "Consultar BCV" en el modal de tasa y el backend responde con `synced: false` (`offlineFallback: true`)
- **THEN** el frontend mantiene la tasa vigente sin errores fatales y muestra un aviso informativo indicando que no se pudo conectar con el BCV y que puede ingresar la tasa manualmente
