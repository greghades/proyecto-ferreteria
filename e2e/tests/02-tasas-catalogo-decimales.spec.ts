import { expect, test } from "@playwright/test";
import { getAuthToken, loginViaUi, logoutViaUi } from "../helpers/auth";
import { assertServerHealthy } from "../helpers/health";
import { uniqueCode, uniqueName } from "../helpers/run-id";

test.describe("02 — Tasas de Cambio, Catálogo y Decimales Estrictos", () => {
  const manualCode = uniqueCode("CAT");
  const manualName = uniqueName("Taladro E2E");
  const autoName = uniqueName("Brocha Auto E2E");

  test.beforeAll(async ({ request }) => {
    await assertServerHealthy(request);
  });

  test("E2E-RATE-01: ADMIN actualiza tasa manual USD → VES", async ({ page }) => {
    await loginViaUi(page, "admin");

    await page.getByRole("button", { name: /Tasa|Bs\./i }).first().click();
    const rateInput = page.locator("#manual-rate-input");
    await expect(rateInput).toBeVisible();
    await rateInput.fill("65.50");
    await page.getByRole("button", { name: /Guardar tasa/i }).click();

    await expect(page.getByText(/Tasa manual actualizada/i)).toBeVisible();
  });

  test("E2E-RATE-02: OPERATOR solo visualiza historial de tasas sin edición", async ({ page }) => {
    await loginViaUi(page, "operator");
    await page.getByRole("button", { name: /Tasa|Bs\./i }).first().click();

    await expect(page.getByText(/Historial de tasa USD/i)).toBeVisible();
    await expect(page.locator("#manual-rate-input")).toHaveCount(0);
    await page.keyboard.press("Escape");
    await logoutViaUi(page);
  });

  test("E2E-CAT-01 y E2E-CAT-02: alta de producto con código manual + oferta USD y código auto INT-XXXX", async ({
    page,
  }) => {
    await loginViaUi(page, "admin");
    await page.goto("/catalogo");

    // 1. Producto con código manual y precio oferta divisas
    await page.getByRole("button", { name: /Nuevo producto/i }).click();
    await page.getByPlaceholder("Dejar vacío para autogenerar INT-XXXX").fill(manualCode);
    await page.getByPlaceholder("Ej: Cable THW #12").fill(manualName);

    const dialog = page.getByRole("dialog");
    const numberInputs = dialog.locator('input[type="number"]');
    await numberInputs.nth(0).fill("10"); // Costo USD
    await numberInputs.nth(2).fill("16"); // Precio venta USD

    const offerSwitch = dialog.locator("#offer-usd-toggle");
    if (await offerSwitch.isVisible()) {
      await offerSwitch.click();
      await dialog.locator('input[type="number"]').last().fill("14");
    }

    await dialog.getByRole("button", { name: /Guardar|Crear producto/i }).click();
    await expect(page.getByText(manualName)).toBeVisible();

    // 2. Producto con código autogenerado INT-XXXX
    await page.getByRole("button", { name: /Nuevo producto/i }).click();
    await page.getByPlaceholder("Ej: Cable THW #12").fill(autoName);
    const dialog2 = page.getByRole("dialog");
    await dialog2.locator('input[type="number"]').nth(0).fill("3");
    await dialog2.locator('input[type="number"]').nth(2).fill("5");
    await dialog2.getByRole("button", { name: /Guardar|Crear producto/i }).click();

    await page.getByPlaceholder("Buscar por código o nombre…").fill(autoName);
    await expect(page.getByText(autoName)).toBeVisible();
    await expect(page.getByText(/INT-\d+/)).toBeVisible();
  });

  test("E2E-CAT-03: backend y catálogo rechazan stock mínimo decimal en unidad entera (Galón/Unidad)", async ({
    request,
  }) => {
    const token = await getAuthToken(request, "admin");
    const headers = { Authorization: `Bearer ${token}` };

    const categoriesResp = await request.get("/api/categories", { headers });
    const unitsResp = await request.get("/api/units", { headers });
    expect(categoriesResp.ok()).toBeTruthy();
    expect(unitsResp.ok()).toBeTruthy();

    const categories = await categoriesResp.json();
    const units = await unitsResp.json();
    const integerUnit = units.find((u: { allowsFraction: boolean }) => !u.allowsFraction);
    expect(integerUnit, "Debe existir al menos una unidad entera en el catálogo").toBeTruthy();

    const badResp = await request.post("/api/products", {
      headers,
      data: {
        code: uniqueCode("DEC-BAD"),
        name: uniqueName("Producto Decimal Inválido"),
        categoryId: categories[0].id,
        baseUnitId: integerUnit.id,
        referenceUnitCostBaseUsd: 5,
        markupPct: 40,
        salePrice: 7,
        minimumStock: 1.5,
      },
    });
    expect(badResp.status()).toBe(400);
  });

  test("E2E-CAT-04: buscador rápido de mostrador para OPERATOR sin exponer costo", async ({ page }) => {
    await loginViaUi(page, "operator");
    await page.goto("/catalogo");

    await page.getByPlaceholder("Buscar por código o nombre…").fill(manualCode);
    await expect(page.getByText(manualName)).toBeVisible();
    await expect(page.getByText(/Costo/i)).toHaveCount(0);
  });
});
