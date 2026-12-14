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
El frontend SHALL mostrar la tasa de cambio vigente obtenida desde el backend en la barra superior, sincronizarla automáticamente de forma no bloqueante al abrir la aplicación o iniciar sesión, habilitar la edición manual y consulta BCV forzada exclusivamente para `ADMIN` conectadas al backend, e invalidar/refrescar los precios dependientes al cambiar la tasa.

#### Scenario: Sincronización automática al abrir la aplicación o iniciar sesión
- **WHEN** un usuario autenticado (`ADMIN` u `OPERATOR`) abre la aplicación con sesión activa o completa el inicio de sesión en `/login`
- **THEN** el frontend carga la tasa vigente y solicita en segundo plano `POST /api/exchange-rates/sync-bcv/auto`; si el backend devuelve una tasa nueva, actualiza el indicador global y los precios calculados en VES sin bloquear la navegación ni mostrar errores cuando el sistema esté offline

#### Scenario: Visualización de tasa para OPERATOR
- **WHEN** un usuario con rol `OPERATOR` inicia sesión y consulta el indicador de tasa en la barra superior
- **THEN** la barra superior muestra la tasa USD → VES actual (con su fuente `BCV` o `MANUAL`), permite consultar el historial de tasas por día (`GET /api/exchange-rates/history`) en modo solo lectura y NO renderiza controles para editar tasa manual ni forzar consulta BCV

#### Scenario: Actualización manual de tasa por ADMIN
- **WHEN** un usuario con rol `ADMIN` abre el modal de tasa en la barra superior, ingresa un valor válido y presiona guardar
- **THEN** el frontend invoca `POST /api/exchange-rates/manual`, actualiza la tasa global mostrada en la barra superior, invalida/refresca las consultas de precios dependientes y muestra una notificación de confirmación

#### Scenario: Consulta BCV offline desde el modal de tasa por ADMIN
- **WHEN** un usuario con rol `ADMIN` presiona "Consultar BCV" en el modal de tasa y el backend responde con `synced: false` (`offlineFallback: true`)
- **THEN** el frontend mantiene la tasa vigente sin errores fatales y muestra un aviso informativo indicando que no se pudo conectar con el BCV y que puede ingresar la tasa manualmente

### Requirement: Visualización de historial diario de tasas y tasa del día en históricos de operaciones
El frontend SHALL mostrar el historial de tasas registradas por fecha (`referenceDate`, `source`, `rateVesPerUsd`, `recordedAt`) desde `GET /api/exchange-rates/history` y mostrar visiblemente la tasa histórica del día (`exchangeRateValue`) en los listados y detalles históricos de ventas y compras.

#### Scenario: Consulta del historial de tasas por día desde la barra superior
- **WHEN** un usuario autenticado abre el diálogo de tasa (o historial de tasas) en la barra superior
- **THEN** la interfaz consulta `GET /api/exchange-rates/history` y lista las tasas ordenadas de la más reciente a la más antigua mostrando fecha de referencia (`referenceDate`), fuente (`BCV` o `MANUAL`) y tasa en Bs./USD

#### Scenario: Visualización de la tasa histórica del día en ventas y compras
- **WHEN** el usuario revisa el historial de ventas en POS/Dashboard o el listado de compras en `/compras`
- **THEN** cada operación muestra la tasa histórica (`exchangeRateValue`) correspondiente al día en que fue registrada, sin recalcularla con la tasa vigente actual
