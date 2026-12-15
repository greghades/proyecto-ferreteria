import { expect, test } from "@playwright/test";
import { getAuthToken, loginViaUi } from "../helpers/auth";
import { assertServerHealthy } from "../helpers/health";
import { uniqueName } from "../helpers/run-id";

test.describe("06 — Proveedores, Compras, Alta Rápida y Cuentas por Pagar (CxP)", () => {
  const supplierName = uniqueName("Distribuidora E2E");
  const supplierDoc = `J-${String(Date.now()).slice(-8)}`;
  const quickProductName = uniqueName("Pintura Rápida Compra E2E");

  test.beforeAll(async ({ request }) => {
    await assertServerHealthy(request);
  });

  test("E2E-COMP-01 y E2E-COMP-02: alta proveedor y alta rápida de producto desde /compras", async ({ page }) => {
    await loginViaUi(page, "admin");
    await page.goto("/compras");

    // 1. Crear proveedor en pestaña Proveedores
    await page.getByRole("tab", { name: /Proveedores/i }).click();
    await page.getByRole("button", { name: /Nuevo proveedor/i }).click();
    const supDialog = page.getByRole("dialog");
    await supDialog.locator("input").first().fill(supplierName);
    await supDialog.locator("#sup-doc").fill(supplierDoc);
    await supDialog.getByRole("button", { name: /Guardar|Crear proveedor/i }).click();
    await expect(page.getByText(supplierName)).toBeVisible();

    // 2. Abrir pestaña Registrar compra y usar modal de alta rápida de producto
    await page.getByRole("tab", { name: /Compras/i }).first().click();
    await page.getByRole("button", { name: /Nuevo producto/i }).click();

    const qpDialog = page.getByRole("dialog");
    await expect(qpDialog.getByText("Registrar producto nuevo en catálogo")).toBeVisible();
    await qpDialog.locator("#qp-name").fill(quickProductName);
    await qpDialog.locator("#qp-cost").fill("7.50");
    await qpDialog.getByRole("button", { name: /Guardar|Crear producto/i }).click();

    await expect(page.getByText(quickProductName).first()).toBeVisible({ timeout: 10_000 });
  });

  test("E2E-COMP-03 y E2E-COMP-04: ciclo DRAFT → CONFIRMED suma stock y genera CxP abonable", async ({
    page,
    request,
  }) => {
    const token = await getAuthToken(request, "admin");
    const headers = { Authorization: `Bearer ${token}` };

    const [suppliers, products, methods] = await Promise.all([
      request.get("/api/suppliers", { headers }).then((r) => r.json()),
      request.get("/api/products", { headers }).then((r) => r.json()),
      request.get("/api/payment-methods", { headers }).then((r) => r.json()),
    ]);

    const supplier = suppliers.find((s: { name: string }) => s.name === supplierName);
    const product = products.find((p: { name: string }) => p.name === quickProductName);
    const usdMethod = methods.find((m: { currency: string; active: boolean }) => m.currency === "USD" && m.active);
    expect(supplier && product && usdMethod, "Faltan datos base de proveedor/producto/método").toBeTruthy();

    const initialStock = Number(product.currentStock || 0);

    // Crear compra a crédito en borrador (DRAFT)
    const draftResp = await request.post("/api/purchases", {
      headers,
      data: {
        supplierId: supplier.id,
        supplierInvoiceRef: `FAC-E2E-${String(Date.now()).slice(-5)}`,
        currency: "USD",
        paymentCondition: "CREDIT",
        items: [{ productId: product.id, quantity: 6, unitCost: 7.5 }],
      },
    });
    expect(draftResp.ok(), `Creación DRAFT falló: HTTP ${draftResp.status()}`).toBeTruthy();
    const draft = await draftResp.json();
    expect(draft.status).toBe("DRAFT");

    // Confirmar compra → debe sumar +6 al inventario y crear CxP
    const confirmResp = await request.post(`/api/purchases/${draft.id}/confirm`, { headers });
    expect(confirmResp.ok()).toBeTruthy();

    const updatedProd = await request.get(`/api/products/${product.id}`, { headers }).then((r) => r.json());
    expect(Number(updatedProd.currentStock)).toBe(initialStock + 6);

    // Abonar CxP sin alterar stock
    const apList = await request.get("/api/accounts-payable", { headers }).then((r) => r.json());
    const ap = apList.find((item: { purchaseId: number }) => item.purchaseId === draft.id);
    expect(ap, "Debe generarse obligación en Cuentas por Pagar").toBeTruthy();

    const payResp = await request.post(`/api/accounts-payable/${ap.id}/payments`, {
      headers,
      data: { paymentMethodId: usdMethod.id, amount: 20, reference: "E2E-CXP-1" },
    });
    expect(payResp.ok()).toBeTruthy();

    // Validar visibilidad en UI /compras
    await loginViaUi(page, "admin");
    await page.goto("/compras");
    await expect(page.getByText(supplierName).first()).toBeVisible();
  });
});
