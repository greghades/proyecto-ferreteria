import { expect, test } from "@playwright/test";
import { CREDENTIALS, loginViaUi, logoutViaUi } from "../helpers/auth";
import { assertServerHealthy } from "../helpers/health";

test.describe("01 — Autenticación, RBAC y Enrutamiento SPA", () => {
  test.beforeAll(async ({ request }) => {
    await assertServerHealthy(request);
  });

  test("E2E-AUTH-01: redirige a /login cuando no existe sesión activa", async ({ page }) => {
    await page.goto("/catalogo");
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByRole("heading", { name: /Ferretería V&M/i })).toBeVisible();
  });

  test("E2E-AUTH-02: muestra alerta de error ante credenciales inválidas", async ({ page }) => {
    await page.goto("/login");
    await page.locator("#login-username").fill(CREDENTIALS.admin.username);
    await page.locator("#login-password").fill("ClaveIncorrecta999!");
    await page.getByRole("button", { name: "Iniciar sesión" }).click();

    await expect(page.getByRole("alert")).toBeVisible();
    await expect(page).toHaveURL(/\/login$/);
  });

  test("E2E-AUTH-03 y E2E-AUTH-04: login ADMIN, navegación completa y recarga directa SPA", async ({ page }) => {
    await loginViaUi(page, "admin");

    await expect(page.getByRole("link", { name: "Dashboard" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Catálogo y precios" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Punto de venta" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Cuentas por cobrar" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Inventario y kardex" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Importar Excel" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Compras y proveedores" })).toBeVisible();

    for (const route of ["/catalogo", "/pos", "/inventario", "/compras"]) {
      await page.goto(route);
      await page.reload();
      await expect(page).toHaveURL(new RegExp(`${route}$`));
      await expect(page.getByText(/404|Not Found/i)).toHaveCount(0);
    }

    await logoutViaUi(page);
  });

  test("E2E-AUTH-05: login OPERATOR restringe módulos exclusivos de ADMIN", async ({ page }) => {
    await loginViaUi(page, "operator");

    await expect(page.getByRole("link", { name: "Catálogo y precios" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Punto de venta" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Cuentas por cobrar" })).toBeVisible();

    await expect(page.getByRole("link", { name: "Dashboard" })).toHaveCount(0);
    await expect(page.getByRole("link", { name: "Inventario y kardex" })).toHaveCount(0);
    await expect(page.getByRole("link", { name: "Importar Excel" })).toHaveCount(0);
    await expect(page.getByRole("link", { name: "Compras y proveedores" })).toHaveCount(0);
    await expect(page.getByRole("button", { name: /Nuevo producto/i })).toHaveCount(0);

    await logoutViaUi(page);
  });

  test("E2E-AUTH-06: /api/** mantiene protección 401 sin token y no sirve HTML del SPA", async ({ request }) => {
    const productsResp = await request.get("/api/products");
    expect(productsResp.status()).toBe(401);

    const unknownApiResp = await request.get("/api/ruta-inexistente-e2e");
    expect([401, 403, 404]).toContain(unknownApiResp.status());
    const contentType = unknownApiResp.headers()["content-type"] || "";
    expect(contentType.includes("text/html")).toBeFalsy();
  });
});
