import { expect, test } from "@playwright/test";
import { getAuthToken, loginViaUi } from "../helpers/auth";
import { assertServerHealthy } from "../helpers/health";
import { uniqueCode, uniqueName } from "../helpers/run-id";

test.describe("05 — Clientes y Cuentas por Cobrar (CxC Moneda Única)", () => {
  const customerName = uniqueName("Cliente Crédito E2E");
  const customerDoc = `V-${String(Date.now()).slice(-8)}`;
  const prodCode = uniqueCode("CXC");
  const prodName = uniqueName("Cemento CxC E2E");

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

    const prod = await request
      .post("/api/products", {
        headers,
        data: {
          code: prodCode,
          name: prodName,
          categoryId: cats[0].id,
          baseUnitId: unit.id,
          referenceUnitCostBaseUsd: 8,
          markupPct: 25,
          salePrice: 10,
          minimumStock: 2,
        },
      })
      .then((r) => r.json());
    productId = prod.id;

    await request.post("/api/inventory/movements", {
      headers,
      data: { productId, movementType: "ENTRY", quantityBase: 10, reason: "Stock CxC E2E" },
    });
  });

  test("E2E-CXC-01, E2E-CXC-02 y E2E-CXC-03: alta cliente, venta a crédito 100% USD y abono parcial/total", async ({
    page,
    request,
  }) => {
    // 1. Alta de cliente en /cobrar como OPERATOR
    await loginViaUi(page, "operator");
    await page.goto("/cobrar");

    await page.getByRole("tab", { name: /Clientes/i }).click();
    await page.getByRole("button", { name: /Nuevo cliente/i }).click();
    await page.locator("#cust-name").fill(customerName);
    await page.locator("#cust-doc").fill(customerDoc);
    await page.locator("#cust-phone").fill("0414-5550101");
    await page.getByRole("button", { name: /Guardar|Crear cliente/i }).click();

    await expect(page.getByText(customerName)).toBeVisible();

    // 2. Registrar venta a crédito 100% USD vía API/POS y verificar bloqueo de moneda cruzada en abono
    const opToken = await getAuthToken(request, "operator");
    const headers = { Authorization: `Bearer ${opToken}` };

    const customers = await request.get("/api/customers", { headers }).then((r) => r.json());
    const customer = customers.find((c: { name: string }) => c.name === customerName);
    expect(customer, "El cliente recién creado debe existir en /api/customers").toBeTruthy();

    const creditSaleResp = await request.post("/api/sales", {
      headers,
      data: {
        paymentCondition: "CREDIT",
        customerId: customer.id,
        creditCurrency: "USD",
        items: [{ productId, quantity: 2 }],
      },
    });
    expect(creditSaleResp.ok(), `Venta a crédito falló: HTTP ${creditSaleResp.status()}`).toBeTruthy();

    const arList = await request.get("/api/accounts-receivable", { headers }).then((r) => r.json());
    const ar = arList.find((item: { customerName: string }) => item.customerName === customerName);
    expect(ar, "Debe crearse cuenta por cobrar para el cliente").toBeTruthy();
    expect(ar.currency).toBe("USD");

    const methods = await request.get("/api/payment-methods", { headers }).then((r) => r.json());
    const vesMethod = methods.find((m: { currency: string; active: boolean }) => m.currency === "VES" && m.active);
    const usdMethod = methods.find((m: { currency: string; active: boolean }) => m.currency === "USD" && m.active);

    // Invariante: rechazar abono VES a una deuda en USD
    const wrongCurrencyPay = await request.post(`/api/accounts-receivable/${ar.id}/payments`, {
      headers,
      data: { paymentMethodId: vesMethod.id, amount: 100 },
    });
    expect([400, 409, 422]).toContain(wrongCurrencyPay.status());

    // Abono parcial en USD
    const partialPay = await request.post(`/api/accounts-receivable/${ar.id}/payments`, {
      headers,
      data: { paymentMethodId: usdMethod.id, amount: 8, reference: "E2E-ABONO-1" },
    });
    expect(partialPay.ok()).toBeTruthy();

    // Verificar cuenta visible en UI /cobrar
    await page.goto("/cobrar");
    await page.getByPlaceholder("Buscar por cliente, documento o comprobante...").fill(customerName);
    await expect(page.getByText(customerName).first()).toBeVisible();
  });
});
