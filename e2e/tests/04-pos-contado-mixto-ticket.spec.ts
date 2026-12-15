import { expect, test } from "@playwright/test";
import { getAuthToken, loginViaUi } from "../helpers/auth";
import { assertServerHealthy } from "../helpers/health";
import { uniqueCode, uniqueName } from "../helpers/run-id";

test.describe("04 — POS Contado, Pagos Mixtos, Ticket 58 mm y Caja", () => {
  const prodCode = uniqueCode("POS");
  const prodName = uniqueName("Esmeriladora POS E2E");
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
        referenceUnitCostBaseUsd: 12,
        markupPct: 50,
        salePrice: 18,
        offerPriceUsd: 15,
        minimumStock: 2,
      },
    });
    expect(created.ok()).toBeTruthy();
    const product = await created.json();
    productId = product.id;

    // Cargar stock inicial para ventas POS
    const stockResp = await request.post("/api/inventory/movements", {
      headers,
      data: {
        productId,
        movementType: "ENTRY",
        quantityBase: 20,
        reason: "Stock inicial POS E2E",
      },
    });
    expect(stockResp.ok()).toBeTruthy();
  });

  test("E2E-POS-01 y E2E-POS-03: venta contado 100% USD con oferta divisas y vista previa ticket 58 mm", async ({
    page,
  }) => {
    await loginViaUi(page, "operator");
    await page.goto("/pos");

    await page.getByPlaceholder("Buscar producto por código o nombre…").fill(prodCode);
    await expect(page.getByText(prodName)).toBeVisible();
    await page.getByText(prodName).first().click();

    // Confirmar venta de contado (el método por defecto es USD, debe sugerir oferta 15 USD)
    await page.getByRole("button", { name: "Confirmar venta" }).click();

    // Validar comprobante térmico 58 mm en diálogo
    const receiptDialog = page.getByRole("dialog");
    await expect(receiptDialog).toBeVisible({ timeout: 15_000 });
    await expect(receiptDialog.getByText(/VTA-\d+/)).toBeVisible();
    await expect(receiptDialog.getByRole("button", { name: /Imprimir/i })).toBeVisible();
  });

  test("E2E-POS-02, E2E-POS-04 y E2E-POS-05: venta con pagos mixtos USD+VES, anulación ADMIN y Resumen de Caja", async ({
    page,
    request,
  }) => {
    const token = await getAuthToken(request, "admin");
    const headers = { Authorization: `Bearer ${token}` };

    const methods = await request.get("/api/payment-methods", { headers }).then((r) => r.json());
    const usdMethod = methods.find((m: { currency: string; active: boolean }) => m.currency === "USD" && m.active);
    const vesMethod = methods.find((m: { currency: string; active: boolean }) => m.currency === "VES" && m.active);
    expect(usdMethod && vesMethod, "Se requieren métodos activos en USD y VES").toBeTruthy();

    const rateResp = await request.get("/api/exchange-rates/current", { headers });
    expect(rateResp.ok()).toBeTruthy();
    const rateData = await rateResp.json();
    const rate = Number(rateData.rateVesPerUsd);

    // Venta con pago mixto: $10 USD + $8 USD equivalentes en VES (= $18 precio regular, sin oferta divisas)
    const saleResp = await request.post("/api/sales", {
      headers,
      data: {
        paymentCondition: "CASH",
        items: [{ productId, quantity: 1 }],
        payments: [
          { paymentMethodId: usdMethod.id, amountOriginal: 10 },
          { paymentMethodId: vesMethod.id, amountOriginal: Number((8 * rate).toFixed(2)) },
        ],
      },
    });
    expect(saleResp.ok(), `Venta mixta falló: HTTP ${saleResp.status()}`).toBeTruthy();
    const sale = await saleResp.json();
    expect(sale.currency).toBe("MIXED");

    // Verificar en UI Dashboard (Resumen Diario de Caja) y anular la venta mixta como ADMIN
    await loginViaUi(page, "admin");
    await page.goto("/pos");
    await expect(page.getByText(sale.receiptNumber)).toBeVisible();

    const cancelResp = await request.post(`/api/sales/${sale.id}/cancel`, {
      headers,
      data: { reason: "Anulación de prueba E2E" },
    });
    expect(cancelResp.ok()).toBeTruthy();

    await page.goto("/");
    await expect(page.locator("#cash-summary-date")).toBeVisible();
  });
});
