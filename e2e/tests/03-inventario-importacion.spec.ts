import { expect, test } from "@playwright/test";
import { createExcelImportFixture } from "../fixtures/excel-fixture";
import { getAuthToken, loginViaUi } from "../helpers/auth";
import { assertServerHealthy } from "../helpers/health";
import { uniqueCode, uniqueName } from "../helpers/run-id";

test.describe("03 — Inventario, Kardex e Importación Masiva Excel", () => {
  const prodCode = uniqueCode("INV");
  const prodName = uniqueName("Martillo Inventario E2E");
  const excelNewCode = uniqueCode("XLS-NEW");
  const excelNewName = uniqueName("Destornillador Excel E2E");
  const excelPendingCode = uniqueCode("XLS-PEND");
  const excelPendingName = uniqueName("Llave Precio Pendiente E2E");

  let productId: number;

  test.beforeAll(async ({ request }) => {
    await assertServerHealthy(request);
    const token = await getAuthToken(request, "admin");
    const headers = { Authorization: `Bearer ${token}` };

    const [cats, units] = await Promise.all([
      request.get("/api/categories", { headers }).then((r) => r.json()),
      request.get("/api/units", { headers }).then((r) => r.json()),
    ]);
    const unit = units.find((u: { allowsFraction: boolean }) => !u.allowsFraction) || units[0];

    const created = await request.post("/api/products", {
      headers,
      data: {
        code: prodCode,
        name: prodName,
        categoryId: cats[0].id,
        baseUnitId: unit.id,
        referenceUnitCostBaseUsd: 6,
        markupPct: 40,
        salePrice: 8.4,
        minimumStock: 5,
      },
    });
    expect(created.ok()).toBeTruthy();
    const body = await created.json();
    productId = body.id;
  });

  test("E2E-INV-01 y E2E-INV-02: entrada manual en Kardex y bloqueo estricto de stock negativo", async ({
    page,
    request,
  }) => {
    await loginViaUi(page, "admin");
    await page.goto("/inventario");

    // Verificar en API que salida mayor a stock es rechazada (invariante quantity_base >= 0)
    const token = await getAuthToken(request, "admin");
    const headers = { Authorization: `Bearer ${token}` };

    const entryResp = await request.post("/api/inventory/movements", {
      headers,
      data: {
        productId,
        movementType: "ENTRY",
        quantityBase: 15,
        reason: "Entrada inicial E2E",
      },
    });
    expect(entryResp.ok()).toBeTruthy();

    const negativeResp = await request.post("/api/inventory/movements", {
      headers,
      data: {
        productId,
        movementType: "EXIT",
        quantityBase: 999,
        reason: "Intento stock negativo E2E",
      },
    });
    expect([400, 409, 422]).toContain(negativeResp.status());

    // Verificar que el Kardex muestra el movimiento registrado en UI
    await page.reload();
    await page.getByPlaceholder("Filtrar por código o nombre…").fill(prodCode);
    await expect(page.getByText(prodName).first()).toBeVisible();
    await expect(page.getByText(/Entrada inicial E2E/i)).toBeVisible();
  });

  test("E2E-IMP-01 y E2E-IMP-02: importación .xlsx con duplicado omitido y Precio pendiente bloqueado en POS", async ({
    page,
  }) => {
    const xlsxPath = createExcelImportFixture({
      newProductCode: excelNewCode,
      newProductName: excelNewName,
      duplicateCode: prodCode,
      pricePendingCode: excelPendingCode,
      pricePendingName: excelPendingName,
    });

    await loginViaUi(page, "admin");
    await page.goto("/importar");

    const fileInput = page.locator('input[type="file"]');
    await fileInput.setInputFiles(xlsxPath);

    // Esperar vista previa y verificar detección de duplicado y precio pendiente
    await expect(page.getByText(excelNewName)).toBeVisible({ timeout: 15_000 });
    await expect(page.getByText(/Duplicado|Omitid/i).first()).toBeVisible();
    await expect(page.getByText(/Precio pendiente/i).first()).toBeVisible();

    await page.getByRole("button", { name: /Confirmar importación/i }).click();
    await expect(page.getByText(/Importación completada|importados/i).first()).toBeVisible({ timeout: 15_000 });

    // Verificar en POS que el producto con "Precio pendiente" no se puede vender
    await page.goto("/pos");
    await page.getByPlaceholder("Buscar producto por código o nombre…").fill(excelPendingCode);
    await expect(page.getByText(excelPendingName)).toBeVisible();
    await expect(page.getByText(/Precio pendiente/i).first()).toBeVisible();
  });
});
