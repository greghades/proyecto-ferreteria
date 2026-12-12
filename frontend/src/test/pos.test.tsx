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
import { Route as PosRoute } from "@/routes/pos";
import {
  clearStoredToken,
  setStoredToken,
  type PaymentMethodDto,
  type ProductDto,
  type SaleDetailDto,
  type SaleSummaryDto,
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
    code: "TAL-01",
    name: "Taladro Percutor",
    referenceUnitCostBaseUsd: 10,
    markupPct: 69,
    effectiveMarkupPct: 69,
    salePrice: 16.9,
    salePriceVes: 1014,
    offerPriceUsd: 15,
    pricePending: false,
    minimumStock: 2,
    currentStock: 10,
    lowStock: false,
    active: true,
    createdAt: "2026-12-11T08:00:00Z",
    updatedAt: "2026-12-11T08:00:00Z",
    units: [],
  },
  {
    id: 102,
    categoryId: 1,
    categoryName: "Herramientas",
    baseUnitId: 1,
    baseUnitName: "Unidad",
    baseUnitAbbreviation: "UND",
    baseUnitAllowsFraction: false,
    code: "PEND-01",
    name: "Llave Ajustable Pendiente",
    referenceUnitCostBaseUsd: 0,
    markupPct: 40,
    effectiveMarkupPct: null,
    salePrice: 0,
    salePriceVes: null,
    offerPriceUsd: null,
    pricePending: true,
    minimumStock: 1,
    currentStock: 5,
    lowStock: false,
    active: true,
    createdAt: "2026-12-11T08:00:00Z",
    updatedAt: "2026-12-11T08:00:00Z",
    units: [],
  },
];

function renderPos(role: "ADMIN" | "OPERATOR") {
  setStoredToken("test-token");
  const today = new Date().toISOString().slice(0, 10);

  let salesSummaries: SaleSummaryDto[] = [
    {
      id: 50,
      receiptNumber: "VTA-000050",
      saleDate: today,
      registeredAt: `${today}T10:00:00Z`,
      currency: "USD",
      exchangeRateValue: 60,
      totalOriginalAmount: 15,
      totalAmountUsd: 15,
      totalVes: 900,
      paymentCondition: "CASH",
      saleStatus: "CONFIRMED",
      createdByUsername: role === "ADMIN" ? "admin" : "operador",
      createdByFullName: role === "ADMIN" ? "Administrador" : "Operador Caja",
      itemsCount: 1,
      cancelledAt: null,
      cancellationReason: null,
    },
  ];

  const createdDetail: SaleDetailDto = {
    id: 51,
    receiptNumber: "VTA-000051",
    saleDate: today,
    registeredAt: `${today}T11:00:00Z`,
    currency: "MIXED",
    exchangeRateValue: 60,
    totalOriginalAmount: 14,
    totalAmountUsd: 14,
    totalVes: 840,
    paidUsd: 14,
    changeUsd: 0,
    changeVes: 0,
    paymentCondition: "CASH",
    saleStatus: "CONFIRMED",
    createdByUsername: "admin",
    createdByFullName: "Administrador",
    cancelledAt: null,
    cancellationReason: null,
    items: [
      {
        id: 1,
        productId: 101,
        productCode: "TAL-01",
        productName: "Taladro Percutor",
        productUnitId: null,
        unitName: "Unidad",
        unitAbbreviation: "UND",
        quantityEntered: 1,
        conversionFactorSnapshot: 1,
        quantityBase: 1,
        catalogUnitPrice: 16.9,
        negotiatedUnitPrice: 14,
        effectiveUnitPrice: 14,
        offerApplied: false,
        authorizedByUsername: "admin",
        historicalUnitCostBaseUsd: role === "ADMIN" ? 10 : null,
        effectiveMarkupPct: role === "ADMIN" ? 40 : null,
        lineTotal: 14,
      },
    ],
    payments: [
      {
        id: 1,
        paymentMethodId: 3,
        paymentMethodName: "Efectivo USD",
        currency: "USD",
        amount: 10,
        exchangeRateValue: 60,
        amountReferenceUsd: 10,
        paidAt: `${today}T11:00:00Z`,
        reference: null,
      },
      {
        id: 2,
        paymentMethodId: 4,
        paymentMethodName: "Punto de Venta",
        currency: "VES",
        amount: 240,
        exchangeRateValue: 60,
        amountReferenceUsd: 4,
        paidAt: `${today}T11:00:00Z`,
        reference: "POS-123",
      },
    ],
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
    if (url.includes("/api/customers")) {
      return new Response(
        JSON.stringify([
          {
            id: 10,
            name: "Constructora Los Andes C.A.",
            documentId: "J-12345678-9",
            phone: "0414-1234567",
            email: null,
            address: null,
            notes: null,
            active: true,
            createdAt: `${today}T08:00:00Z`,
            updatedAt: `${today}T08:00:00Z`,
          },
        ]),
        { status: 200 },
      );
    }
    if (url.includes("/api/products")) {
      return new Response(JSON.stringify(productsFixture), { status: 200 });
    }
    if (url.includes("/api/sales/") && url.endsWith("/cancel") && method === "POST") {
      salesSummaries = salesSummaries.map((s) =>
        s.id === 50 ? { ...s, saleStatus: "CANCELLED", cancellationReason: "Error" } : s,
      );
      return new Response(
        JSON.stringify({
          ...createdDetail,
          id: 50,
          receiptNumber: "VTA-000050",
          saleStatus: "CANCELLED",
          cancellationReason: "Error",
        }),
        { status: 200 },
      );
    }
    if (url.includes("/api/sales") && method === "POST") {
      return new Response(JSON.stringify(createdDetail), { status: 201 });
    }
    if (url.includes("/api/sales")) {
      return new Response(JSON.stringify(salesSummaries), { status: 200 });
    }

    return new Response(JSON.stringify({ message: "Not found" }), { status: 404 });
  });

  vi.stubGlobal("fetch", fetchMock);

  const PosComponent = PosRoute.options.component!;
  const rootRoute = createRootRoute({
    component: () => (
      <AuthProvider>
        <Outlet />
        <Toaster />
      </AuthProvider>
    ),
  });
  const posRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/pos",
    component: PosComponent,
  });
  const routeTree = rootRoute.addChildren([posRoute]);
  const router = createRouter({
    routeTree,
    history: createMemoryHistory({ initialEntries: ["/pos"] }),
  });

  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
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
});

describe("POS /pos conectado a la API real", () => {
  it("OPERATOR ve los 6 métodos reales, bloquea Precio pendiente, recalcula oferta al mezclar VES y no ve negociación ni anulación", async () => {
    renderPos("OPERATOR");

    const methodSelect = await screen.findByLabelText("Método de pago");
    await waitFor(() => {
      expect(methodSelect.querySelectorAll("option")).toHaveLength(6);
    });

    // Seleccionar Efectivo USD
    fireEvent.change(methodSelect, { target: { value: "3" } });

    const searchInput = screen.getByLabelText("Buscar producto");
    fireEvent.change(searchInput, { target: { value: "Taladro" } });

    await screen.findByText("Precio pendiente");
    fireEvent.click(screen.getByText("Llave Ajustable Pendiente"));
    expect(screen.queryByLabelText("Precio negociado Llave Ajustable Pendiente")).toBeNull();

    // Agregar Taladro Percutor (oferta 15.00 USD porque es 100% USD)
    fireEvent.click(screen.getByText("Taladro Percutor"));
    await screen.findByText("Oferta USD");

    // OPERATOR no ve input de precio negociado ni botón Anular
    expect(screen.queryByLabelText("Precio negociado Taladro Percutor")).toBeNull();
    expect(screen.queryByRole("button", { name: /Anular/i })).toBeNull();

    // Agregar pago en Efectivo USD (10)
    fireEvent.change(screen.getByLabelText("Monto"), { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: "Agregar" }));
    expect(screen.getByText("Oferta USD")).toBeInTheDocument();

    // Agregar pago en Punto de Venta (VES) -> revierte oferta a precio regular 16.90
    fireEvent.change(methodSelect, { target: { value: "4" } });
    fireEvent.change(screen.getByLabelText("Monto"), { target: { value: "200" } });
    fireEvent.click(screen.getByRole("button", { name: "Agregar" }));

    await waitFor(() => {
      expect(screen.queryByText("Oferta USD")).toBeNull();
    });
    expect(
      screen.getByText(/El precio de oferta en divisas aplica solo para pagos 100% USD/i),
    ).toBeInTheDocument();
  });

  it("ADMIN negocia precio, confirma venta mixta y abre el comprobante imprimible de Ferretería V&M", async () => {
    const { fetchMock } = renderPos("ADMIN");

    const methodSelect = await screen.findByLabelText("Método de pago");
    await waitFor(() => {
      expect(methodSelect.querySelectorAll("option")).toHaveLength(6);
    });

    // ADMIN sí ve botón Anular en Ventas de hoy
    await screen.findByRole("button", { name: /Anular/i });

    const searchInput = screen.getByLabelText("Buscar producto");
    fireEvent.change(searchInput, { target: { value: "Taladro" } });
    await screen.findByText("Taladro Percutor");
    fireEvent.click(screen.getByText("Taladro Percutor"));

    // ADMIN negocia precio a 14.00 USD
    const negotiatedInput = await screen.findByLabelText("Precio negociado Taladro Percutor");
    fireEvent.change(negotiatedInput, { target: { value: "14" } });

    fireEvent.change(methodSelect, { target: { value: "3" } });
    fireEvent.change(screen.getByLabelText("Monto"), { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: "Agregar" }));

    fireEvent.change(methodSelect, { target: { value: "4" } });
    fireEvent.change(screen.getByLabelText("Monto"), { target: { value: "240" } });
    fireEvent.click(screen.getByRole("button", { name: "Agregar" }));

    const confirmBtn = screen.getByRole("button", { name: "Confirmar venta" });
    await waitFor(() => expect(confirmBtn).not.toBeDisabled());
    fireEvent.click(confirmBtn);

    await screen.findByText("COMPROBANTE INTERNO (NO FISCAL)");
    expect(screen.getByText("Ferretería V&M")).toBeInTheDocument();
    expect(screen.getByText("Construimos tus sueños")).toBeInTheDocument();
    expect(screen.getAllByText("VTA-000051").length).toBeGreaterThan(0);

    const postSaleCall = fetchMock.mock.calls.find(
      ([url, init]) =>
        typeof url === "string" && url.endsWith("/api/sales") && init?.method === "POST",
    );
    expect(postSaleCall).toBeDefined();
    const sentBody = JSON.parse(String(postSaleCall?.[1]?.body));
    expect(sentBody.items[0].negotiatedUnitPriceUsd).toBe(14);
    expect(sentBody.payments).toHaveLength(2);
  });

  it("permite borrar y reescribir la cantidad en el carrito sin eliminar el producto y solo elimina con el botón Quitar", async () => {
    renderPos("OPERATOR");

    const searchInput = await screen.findByLabelText("Buscar producto");
    fireEvent.change(searchInput, { target: { value: "Taladro" } });
    await screen.findByText("Taladro Percutor");
    fireEvent.click(screen.getByText("Taladro Percutor"));

    const qtyInput = await screen.findByLabelText("Cantidad Taladro Percutor");
    expect(qtyInput).toHaveValue(1);

    // Borrar el número no elimina el producto del carrito
    fireEvent.change(qtyInput, { target: { value: "" } });
    expect(screen.getByLabelText("Cantidad Taladro Percutor")).toHaveValue(null);
    expect(screen.getByRole("button", { name: "Confirmar venta" })).toBeDisabled();

    // Escribir un nuevo número actualiza la cantidad normalmente
    fireEvent.change(qtyInput, { target: { value: "3" } });
    expect(screen.getByLabelText("Cantidad Taladro Percutor")).toHaveValue(3);

    // Solo el botón de eliminar (Quitar) remueve el producto del carrito
    fireEvent.click(screen.getByRole("button", { name: "Quitar" }));
    expect(screen.queryByLabelText("Cantidad Taladro Percutor")).toBeNull();
    expect(screen.getByText("Agrega productos con el buscador")).toBeInTheDocument();
  });

  it("permite registrar venta a crédito en moneda única USD con cliente obligatorio y oferta aplicada", async () => {
    const { fetchMock } = renderPos("OPERATOR");

    const searchInput = await screen.findByLabelText("Buscar producto");
    fireEvent.change(searchInput, { target: { value: "Taladro" } });
    await screen.findByText("Taladro Percutor");
    fireEvent.click(screen.getByText("Taladro Percutor"));

    fireEvent.click(screen.getByRole("button", { name: "Crédito" }));
    const customerSelect = await screen.findByLabelText("Cliente");
    await waitFor(() => expect(screen.getByText(/Constructora Los Andes/)).toBeInTheDocument());
    fireEvent.change(customerSelect, { target: { value: "10" } });

    const currencySelect = screen.getByLabelText("Moneda del crédito");
    fireEvent.change(currencySelect, { target: { value: "USD" } });

    const confirmBtn = screen.getByRole("button", { name: "Confirmar venta a crédito" });
    await waitFor(() => expect(confirmBtn).not.toBeDisabled());
    fireEvent.click(confirmBtn);

    await screen.findByText("COMPROBANTE INTERNO (NO FISCAL)");

    const postSaleCall = fetchMock.mock.calls.find(
      ([url, init]) =>
        typeof url === "string" && url.endsWith("/api/sales") && init?.method === "POST",
    );
    expect(postSaleCall).toBeDefined();
    const sentBody = JSON.parse(String(postSaleCall?.[1]?.body));
    expect(sentBody.paymentCondition).toBe("CREDIT");
    expect(sentBody.currency).toBe("USD");
    expect(sentBody.customerId).toBe(10);
    expect(sentBody.payments).toEqual([]);
  });
});
