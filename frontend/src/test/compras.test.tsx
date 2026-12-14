import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  Outlet,
  createMemoryHistory,
  createRootRoute,
  createRoute,
  createRouter,
  RouterProvider,
} from "@tanstack/react-router";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { Toaster } from "@/components/ui/sonner";
import { AuthProvider } from "@/lib/auth";
import { Route as ComprasRoute } from "@/routes/compras";
import {
  clearStoredToken,
  setStoredToken,
  type AccountPayableDetailDto,
  type AccountPayableSummaryDto,
  type PaymentMethodDto,
  type ProductDto,
  type PurchaseDetailDto,
  type PurchaseSummaryDto,
  type SupplierDto,
} from "@/services/api";

const paymentMethodsFixture: PaymentMethodDto[] = [
  { id: 1, name: "Zelle", currency: "USD", active: true },
  { id: 2, name: "Binance", currency: "USD", active: true },
  { id: 3, name: "Efectivo USD", currency: "USD", active: true },
  { id: 4, name: "Punto de Venta", currency: "VES", active: true },
  { id: 5, name: "Transferencia VES", currency: "VES", active: true },
  { id: 6, name: "Efectivo VES", currency: "VES", active: true },
];

const productsFixture: ProductDto[] = [
  {
    id: 101,
    categoryId: 1,
    categoryName: "Herramientas",
    baseUnitId: 1,
    baseUnitName: "Unidad",
    baseUnitAbbreviation: "UND",
    baseUnitAllowsFraction: false,
    code: "ESM-01",
    name: "Esmeril Angular",
    referenceUnitCostBaseUsd: 10,
    markupPct: 40,
    effectiveMarkupPct: 40,
    salePrice: 14,
    salePriceVes: 840,
    offerPriceUsd: null,
    pricePending: false,
    minimumStock: 2,
    currentStock: 5,
    lowStock: false,
    active: true,
    createdAt: "2026-12-11T08:00:00Z",
    updatedAt: "2026-12-11T08:00:00Z",
    units: [],
  },
];

function renderCompras(role: "ADMIN" | "OPERATOR") {
  setStoredToken("test-token");
  const today = new Date().toISOString().slice(0, 10);

  let suppliers: SupplierDto[] = [
    {
      id: 20,
      name: "Distribuidora Ferretera C.A.",
      documentId: "J-98765432-1",
      contactName: "Carlos Pérez",
      phone: "0412-5550000",
      email: null,
      address: null,
      notes: null,
      active: true,
      createdAt: `${today}T08:00:00Z`,
      updatedAt: `${today}T08:00:00Z`,
    },
  ];

  let purchases: PurchaseSummaryDto[] = [];

  const baseAp: AccountPayableSummaryDto = {
    id: 301,
    purchaseId: 401,
    purchaseNumber: "CMP-000401",
    supplierReference: "FAC-401",
    purchaseDate: today,
    supplierId: 20,
    supplierName: "Distribuidora Ferretera C.A.",
    supplierDocumentId: "J-98765432-1",
    supplierPhone: "0412-5550000",
    currency: "USD",
    originalAmount: 120,
    outstandingAmount: 120,
    originalAmountUsd: 120,
    outstandingAmountUsd: 120,
    dueDate: today,
    overdue: true,
    dueSoon: false,
    status: "UNPAID",
    createdAt: `${today}T09:00:00Z`,
  };

  let payables: AccountPayableSummaryDto[] = [baseAp];

  let apDetail: AccountPayableDetailDto = {
    ...baseAp,
    items: [],
    payments: [],
  };

  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === "string" ? input : input.toString();
    const method = init?.method ?? "GET";

    if (url.endsWith("/api/auth/me")) {
      return new Response(
        JSON.stringify({
          id: role === "ADMIN" ? 1 : 2,
          username: role === "ADMIN" ? "admin" : "operador",
          fullName: role === "ADMIN" ? "Administrador" : "Operador Caja",
          role,
        }),
        { status: 200 },
      );
    }
    if (url.endsWith("/api/exchange-rates/current")) {
      return new Response(
        JSON.stringify({
          id: 1,
          rateDate: today,
          source: "MANUAL",
          rateVesPerUsd: 60,
          recordedAt: `${today}T08:00:00Z`,
        }),
        { status: 200 },
      );
    }
    if (url.endsWith("/api/payment-methods")) {
      return new Response(JSON.stringify(paymentMethodsFixture), { status: 200 });
    }
    if (url.includes("/api/products")) {
      return new Response(JSON.stringify(productsFixture), { status: 200 });
    }
    if (url.includes("/api/suppliers") && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}"));
      const created: SupplierDto = {
        id: 21,
        name: body.name,
        documentId: body.documentId ?? null,
        contactName: body.contactName ?? null,
        phone: body.phone ?? null,
        email: body.email ?? null,
        address: body.address ?? null,
        notes: body.notes ?? null,
        active: true,
        createdAt: `${today}T10:00:00Z`,
        updatedAt: `${today}T10:00:00Z`,
      };
      suppliers = [...suppliers, created];
      return new Response(JSON.stringify(created), { status: 201 });
    }
    if (url.includes("/api/suppliers")) {
      return new Response(JSON.stringify(suppliers), { status: 200 });
    }
    if (url.includes("/api/purchases") && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}"));
      const created: PurchaseDetailDto = {
        id: 402,
        purchaseNumber: "CMP-000402",
        purchaseDate: today,
        registeredAt: `${today}T10:00:00Z`,
        supplierId: body.supplierId,
        supplierName: "Distribuidora Ferretera C.A.",
        supplierDocumentId: "J-98765432-1",
        supplierReference: body.supplierReference ?? null,
        currency: body.currency,
        exchangeRateValue: 60,
        exchangeRateSource: "MANUAL",
        totalOriginalAmount: 120,
        totalAmountUsd: 120,
        paymentCondition: body.paymentCondition,
        purchaseStatus: body.confirmImmediately ? "CONFIRMED" : "DRAFT",
        updateCatalogCost: body.updateCatalogCost,
        dueDate: body.dueDate ?? null,
        createdByFullName: "Administrador",
        confirmedByFullName: body.confirmImmediately ? "Administrador" : null,
        confirmedAt: body.confirmImmediately ? `${today}T10:00:00Z` : null,
        cancelledAt: null,
        cancellationReason: null,
        notes: null,
        items: [],
      };
      purchases = [
        {
          id: 402,
          purchaseNumber: "CMP-000402",
          purchaseDate: today,
          registeredAt: `${today}T10:00:00Z`,
          supplierId: body.supplierId,
          supplierName: "Distribuidora Ferretera C.A.",
          supplierReference: body.supplierReference ?? null,
          currency: body.currency,
          exchangeRateValue: 60,
          totalOriginalAmount: 120,
          totalAmountUsd: 120,
          paymentCondition: body.paymentCondition,
          purchaseStatus: body.confirmImmediately ? "CONFIRMED" : "DRAFT",
          updateCatalogCost: body.updateCatalogCost,
          dueDate: body.dueDate ?? null,
          itemsCount: 1,
          confirmedAt: body.confirmImmediately ? `${today}T10:00:00Z` : null,
          cancelledAt: null,
          cancellationReason: null,
        },
      ];
      return new Response(JSON.stringify(created), { status: 201 });
    }
    if (url.includes("/api/purchases")) {
      return new Response(JSON.stringify(purchases), { status: 200 });
    }
    if (url.includes("/api/accounts-payable/301/payments") && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}"));
      apDetail = {
        ...apDetail,
        outstandingAmount: 70,
        outstandingAmountUsd: 70,
        status: "PARTIALLY_PAID",
        payments: [
          {
            id: 901,
            paymentMethodId: body.paymentMethodId,
            paymentMethodName: "Zelle",
            currency: "USD",
            amount: body.amount,
            exchangeRateValue: 60,
            amountReferenceUsd: body.amount,
            paidAt: `${today}T11:00:00Z`,
            reference: body.reference ?? null,
            recordedByUsername: "admin",
            recordedByFullName: "Administrador",
          },
        ],
      };
      payables = [{ ...baseAp, outstandingAmount: 70, outstandingAmountUsd: 70, status: "PARTIALLY_PAID" }];
      return new Response(JSON.stringify(apDetail), { status: 201 });
    }
    if (url.includes("/api/accounts-payable/301")) {
      return new Response(JSON.stringify(apDetail), { status: 200 });
    }
    if (url.includes("/api/accounts-payable")) {
      return new Response(JSON.stringify(payables), { status: 200 });
    }

    return new Response(JSON.stringify({ message: "Not found" }), { status: 404 });
  });

  vi.stubGlobal("fetch", fetchMock);

  const ComprasComponent = ComprasRoute.options.component!;
  const rootRoute = createRootRoute({
    component: () => (
      <AuthProvider>
        <Outlet />
        <Toaster />
      </AuthProvider>
    ),
  });
  const comprasRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/compras",
    component: ComprasComponent,
  });

  const router = createRouter({
    routeTree: rootRoute.addChildren([comprasRoute]),
    history: createMemoryHistory({ initialEntries: ["/compras"] }),
  });

  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });

  render(
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );

  return { fetchMock };
}

afterEach(() => {
  cleanup();
  clearStoredToken();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("ComprasPage (/compras)", () => {
  it("bloquea el acceso a /compras para OPERATOR", async () => {
    const { fetchMock } = renderCompras("OPERATOR");

    await screen.findByText(/Acceso restringido|Solo administradores/i);
    const purchasesCall = fetchMock.mock.calls.find(
      ([url]) => typeof url === "string" && url.includes("/api/purchases"),
    );
    expect(purchasesCall).toBeUndefined();
  });

  it("permite confirmar compra, ver alertas de vencimiento CxP y abonar solo en la moneda de la deuda", async () => {
    const { fetchMock } = renderCompras("ADMIN");

    const supplierSelect = await screen.findByLabelText("Proveedor");
    await waitFor(() =>
      expect(screen.getAllByText(/Distribuidora Ferretera/).length).toBeGreaterThan(0),
    );
    fireEvent.change(supplierSelect, { target: { value: "20" } });

    const prodSearchInput = screen.getByLabelText("Buscar producto");
    fireEvent.change(prodSearchInput, { target: { value: "Esmeril" } });
    const prodOption = await screen.findByText(/ESM-01 — Esmeril Angular/);
    fireEvent.click(prodOption);
    fireEvent.change(screen.getByLabelText("Cantidad compra"), { target: { value: "10" } });
    fireEvent.change(screen.getByLabelText("Costo unitario"), { target: { value: "12" } });
    fireEvent.click(screen.getByRole("button", { name: "Agregar" }));

    // Sin fecha de vencimiento en compra a crédito debe bloquear el envío
    fireEvent.click(screen.getByRole("button", { name: "Confirmar compra" }));
    await screen.findByText(/fecha de vencimiento es obligatoria/i);

    fireEvent.change(screen.getByLabelText("Fecha de vencimiento"), {
      target: { value: "2026-12-25" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Confirmar compra" }));
    await screen.findByText("CMP-000402");

    // Cambiar a Cuentas por Pagar y verificar alerta + métodos filtrados a USD
    fireEvent.click(screen.getByRole("button", { name: /Cuentas por Pagar/ }));
    await screen.findByText("CMP-000401");
    expect(screen.getByText(/Alertas de vencimiento/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Ver / Abonar" }));
    const methodSelect = await screen.findByLabelText("Método de pago CxP");
    const optionTexts = Array.from(methodSelect.querySelectorAll("option")).map(
      (o) => o.textContent,
    );
    expect(optionTexts).toEqual([
      "Zelle (USD)",
      "Binance (USD)",
      "Efectivo USD (USD)",
    ]);

    fireEvent.change(screen.getByLabelText("Monto pago CxP"), { target: { value: "50" } });
    fireEvent.change(screen.getByLabelText("Referencia pago CxP"), {
      target: { value: "Z-50" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Registrar pago" }));

    await waitFor(() => {
      const payCall = fetchMock.mock.calls.find(
        ([url, init]) =>
          typeof url === "string" &&
          url.includes("/api/accounts-payable/301/payments") &&
          init?.method === "POST",
      );
      expect(payCall).toBeDefined();
    });
    await screen.findByText("Z-50");
  }, 15000);

  it("permite crear un proveedor desde la pestaña Proveedores", async () => {
    const { fetchMock } = renderCompras("ADMIN");

    await screen.findByLabelText("Proveedor");
    fireEvent.click(screen.getByRole("button", { name: "Proveedores" }));

    fireEvent.click(screen.getByRole("button", { name: "Nuevo proveedor" }));
    fireEvent.change(screen.getByLabelText("Nombre o razón social *"), {
      target: { value: "Importadora Industrial S.A." },
    });
    fireEvent.click(screen.getByRole("button", { name: "Guardar" }));

    await waitFor(() => {
      const supCall = fetchMock.mock.calls.find(
        ([url, init]) =>
          typeof url === "string" &&
          url.endsWith("/api/suppliers") &&
          init?.method === "POST",
      );
      expect(supCall).toBeDefined();
    });
    await screen.findByText("Importadora Industrial S.A.");
  });

  it("bloquea cantidades decimales en líneas de compra cuya unidad es solo entera", async () => {
    const { fetchMock } = renderCompras("ADMIN");

    await screen.findByLabelText("Proveedor");
    fireEvent.change(screen.getByLabelText("Buscar producto"), {
      target: { value: "Esmeril" },
    });
    const prodOption = await screen.findByText(/ESM-01 — Esmeril Angular/);
    fireEvent.click(prodOption);

    expect(screen.getByText("Solo enteros")).toBeInTheDocument();
    const qtyInput = screen.getByLabelText("Cantidad compra") as HTMLInputElement;
    expect(qtyInput.step).toBe("1");

    fireEvent.change(qtyInput, { target: { value: "1.37" } });
    fireEvent.change(screen.getByLabelText("Costo unitario"), { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: "Agregar" }));

    expect(screen.queryByText("1.37")).not.toBeInTheDocument();
    const postPurchaseCalls = fetchMock.mock.calls.filter(
      ([url, init]) => typeof url === "string" && url.endsWith("/api/purchases") && init?.method === "POST",
    );
    expect(postPurchaseCalls).toHaveLength(0);
  });
});
