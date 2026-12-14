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
import { Route as CobrarRoute } from "@/routes/cobrar";
import {
  clearStoredToken,
  setStoredToken,
  type AccountReceivableDetailDto,
  type AccountReceivableSummaryDto,
  type CustomerDto,
  type PaymentMethodDto,
} from "@/services/api";

const paymentMethodsFixture: PaymentMethodDto[] = [
  { id: 1, name: "Zelle", currency: "USD", active: true },
  { id: 2, name: "Binance", currency: "USD", active: true },
  { id: 3, name: "Efectivo USD", currency: "USD", active: true },
  { id: 4, name: "Punto de Venta", currency: "VES", active: true },
  { id: 5, name: "Transferencia VES", currency: "VES", active: true },
  { id: 6, name: "Efectivo VES", currency: "VES", active: true },
];

function renderCobrar(role: "ADMIN" | "OPERATOR" = "OPERATOR") {
  setStoredToken("test-token");
  const today = new Date().toISOString().slice(0, 10);

  let customers: CustomerDto[] = [
    {
      id: 10,
      name: "Constructora Los Andes C.A.",
      documentId: "J-12345678-9",
      phone: "0414-1234567",
      email: "andes@example.com",
      address: "Av. Principal",
      notes: null,
      active: true,
      createdAt: `${today}T08:00:00Z`,
      updatedAt: `${today}T08:00:00Z`,
    },
  ];

  const baseArSummary: AccountReceivableSummaryDto = {
    id: 201,
    saleId: 501,
    receiptNumber: "VTA-000501",
    saleDate: today,
    customerId: 10,
    customerName: "Constructora Los Andes C.A.",
    customerDocumentId: "J-12345678-9",
    customerPhone: "0414-1234567",
    currency: "USD",
    originalAmount: 100,
    outstandingAmount: 100,
    originalAmountUsd: 100,
    outstandingAmountUsd: 100,
    dueDate: today,
    overdue: false,
    status: "UNPAID",
    createdAt: `${today}T09:00:00Z`,
  };

  let arList: AccountReceivableSummaryDto[] = [baseArSummary];

  let arDetail: AccountReceivableDetailDto = {
    ...baseArSummary,
    items: [
      {
        id: 1,
        productId: 101,
        productCode: "TAL-01",
        productName: "Taladro Percutor",
        productUnitId: null,
        unitName: "Unidad",
        unitAbbreviation: "UND",
        quantityEntered: 2,
        conversionFactorSnapshot: 1,
        quantityBase: 2,
        catalogUnitPrice: 50,
        negotiatedUnitPrice: null,
        effectiveUnitPrice: 50,
        offerApplied: false,
        authorizedByUsername: null,
        historicalUnitCostBaseUsd: null,
        effectiveMarkupPct: null,
        lineTotal: 100,
      },
    ],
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
    if (url.includes("/api/accounts-receivable/201/payments") && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}"));
      arDetail = {
        ...arDetail,
        outstandingAmount: 60,
        outstandingAmountUsd: 60,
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
            recordedByUsername: "operador",
            recordedByFullName: "Operador Caja",
          },
        ],
      };
      arList = [{ ...baseArSummary, outstandingAmount: 60, outstandingAmountUsd: 60, status: "PARTIALLY_PAID" }];
      return new Response(JSON.stringify(arDetail), { status: 201 });
    }
    if (url.includes("/api/accounts-receivable/201")) {
      return new Response(JSON.stringify(arDetail), { status: 200 });
    }
    if (url.includes("/api/accounts-receivable")) {
      return new Response(JSON.stringify(arList), { status: 200 });
    }
    if (url.includes("/api/customers") && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}"));
      const created: CustomerDto = {
        id: 11,
        name: body.name,
        documentId: body.documentId ?? null,
        phone: body.phone ?? null,
        email: body.email ?? null,
        address: body.address ?? null,
        notes: body.notes ?? null,
        active: true,
        createdAt: `${today}T12:00:00Z`,
        updatedAt: `${today}T12:00:00Z`,
      };
      customers = [...customers, created];
      return new Response(JSON.stringify(created), { status: 201 });
    }
    if (url.includes("/api/customers")) {
      return new Response(JSON.stringify(customers), { status: 200 });
    }

    return new Response(JSON.stringify({ message: "Not found" }), { status: 404 });
  });

  vi.stubGlobal("fetch", fetchMock);

  const CobrarComponent = CobrarRoute.options.component!;
  const rootRoute = createRootRoute({
    component: () => (
      <AuthProvider>
        <Outlet />
        <Toaster />
      </AuthProvider>
    ),
  });
  const cobrarRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/cobrar",
    component: CobrarComponent,
  });

  const router = createRouter({
    routeTree: rootRoute.addChildren([cobrarRoute]),
    history: createMemoryHistory({ initialEntries: ["/cobrar"] }),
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

describe("CobrarPage (/cobrar)", () => {
  it("filtra estrictamente los métodos de pago por la moneda de la deuda y registra un abono parcial", async () => {
    const { fetchMock } = renderCobrar("OPERATOR");

    await screen.findByText("VTA-000501");
    expect(screen.getByText("Constructora Los Andes C.A.")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Ver / Abonar" }));

    const methodSelect = await screen.findByLabelText("Método de pago del abono");
    const optionTexts = Array.from(methodSelect.querySelectorAll("option")).map(
      (o) => o.textContent,
    );
    expect(optionTexts).toEqual([
      "Zelle (USD)",
      "Binance (USD)",
      "Efectivo USD (USD)",
    ]);

    fireEvent.change(screen.getByLabelText("Monto del abono"), { target: { value: "40" } });
    fireEvent.change(screen.getByLabelText("Referencia del abono"), {
      target: { value: "ZELLE-777" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Registrar abono" }));

    await waitFor(() => {
      const postCall = fetchMock.mock.calls.find(
        ([url, init]) =>
          typeof url === "string" &&
          url.includes("/api/accounts-receivable/201/payments") &&
          init?.method === "POST",
      );
      expect(postCall).toBeDefined();
    });

    await screen.findByText("ZELLE-777");
  }, 15000);

  it("permite cambiar a la pestaña Clientes y registrar un cliente nuevo", async () => {
    const { fetchMock } = renderCobrar("OPERATOR");

    await screen.findByText("VTA-000501");
    fireEvent.click(screen.getByRole("button", { name: "Clientes" }));

    await screen.findByText("Constructora Los Andes C.A.");
    fireEvent.click(screen.getByRole("button", { name: "Nuevo cliente" }));

    fireEvent.change(screen.getByLabelText("Nombre o razón social *"), {
      target: { value: "Ferretería Aliada C.A." },
    });
    fireEvent.click(screen.getByRole("button", { name: "Guardar" }));

    await waitFor(() => {
      const postCust = fetchMock.mock.calls.find(
        ([url, init]) =>
          typeof url === "string" &&
          url.endsWith("/api/customers") &&
          init?.method === "POST",
      );
      expect(postCust).toBeDefined();
    });

    await screen.findByText("Ferretería Aliada C.A.");
  });
});
