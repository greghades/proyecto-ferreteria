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
import { StoreProvider } from "@/lib/store";
import { Route as IndexRoute } from "@/routes/index";
import { clearStoredToken, setStoredToken } from "@/services/api";

afterEach(() => {
  cleanup();
  clearStoredToken();
  vi.unstubAllGlobals();
});

describe("Dashboard / y Resumen Diario de Caja conectado a la API real", () => {
  it("muestra KPIs reales, Resumen Diario de Caja y recarga al cambiar la fecha", async () => {
    setStoredToken("admin-token");
    const today = new Date().toISOString().slice(0, 10);

    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = typeof input === "string" ? input : input.toString();

      if (url.endsWith("/api/auth/me")) {
        return new Response(
          JSON.stringify({ id: 1, username: "admin", fullName: "Admin", role: "ADMIN" }),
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
      if (url.includes("/api/cash-summary")) {
        const isPast = url.includes("2026-12-01");
        return new Response(
          JSON.stringify({
            date: isPast ? "2026-12-01" : today,
            confirmedSalesCount: isPast ? 1 : 2,
            cancelledSalesCount: 1,
            totalSalesUsd: isPast ? 50 : 216.8,
            totalSalesVes: isPast ? 3000 : 13008,
            totalCollectedUsd: isPast ? 50 : 100,
            totalCollectedVes: isPast ? 0 : 7008,
            totalCollectedReferenceUsd: isPast ? 50 : 216.8,
            byPaymentMethod: [
              {
                paymentMethodId: 1,
                paymentMethodName: "Zelle",
                currency: "USD",
                paymentCount: isPast ? 1 : 0,
                totalOriginalAmount: isPast ? 50 : 0,
                totalReferenceUsd: isPast ? 50 : 0,
              },
              {
                paymentMethodId: 3,
                paymentMethodName: "Efectivo USD",
                currency: "USD",
                paymentCount: isPast ? 0 : 1,
                totalOriginalAmount: isPast ? 0 : 100,
                totalReferenceUsd: isPast ? 0 : 100,
              },
              {
                paymentMethodId: 4,
                paymentMethodName: "Punto de Venta",
                currency: "VES",
                paymentCount: isPast ? 0 : 2,
                totalOriginalAmount: isPast ? 0 : 7008,
                totalReferenceUsd: isPast ? 0 : 116.8,
              },
            ],
          }),
          { status: 200 },
        );
      }
      if (url.includes("/api/products")) {
        return new Response(
          JSON.stringify([
            {
              id: 1,
              categoryId: 1,
              categoryName: "General",
              baseUnitId: 1,
              baseUnitName: "Unidad",
              baseUnitAbbreviation: "UND",
              baseUnitAllowsFraction: false,
              code: "PRD-01",
              name: "Martillo",
              referenceUnitCostBaseUsd: 5,
              markupPct: 40,
              effectiveMarkupPct: 40,
              salePrice: 7,
              salePriceVes: 420,
              offerPriceUsd: null,
              pricePending: false,
              minimumStock: 10,
              currentStock: 3,
              lowStock: true,
              active: true,
              createdAt: `${today}T08:00:00Z`,
              updatedAt: `${today}T08:00:00Z`,
              units: [],
            },
          ]),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/inventory/low-stock")) {
        return new Response(
          JSON.stringify([
            {
              productId: 1,
              productCode: "PRD-01",
              productName: "Martillo",
              categoryName: "General",
              baseUnitAbbreviation: "UND",
              currentStock: 3,
              minimumStock: 10,
              outOfStock: false,
            },
          ]),
          { status: 200 },
        );
      }
      if (url.includes("/api/inventory/movements")) {
        return new Response(
          JSON.stringify([
            {
              id: 10,
              productId: 1,
              productCode: "PRD-01",
              productName: "Martillo",
              baseUnitAbbreviation: "UND",
              movementType: "EXIT",
              referenceType: "SALE",
              referenceId: 50,
              quantityBaseSigned: -2,
              quantityBefore: 5,
              quantityAfter: 3,
              reason: "Venta VTA-000050",
              userId: 1,
              userFullName: "Admin",
              occurredAt: `${today}T10:00:00Z`,
            },
          ]),
          { status: 200 },
        );
      }
      if (url.includes("/api/sales")) {
        return new Response(
          JSON.stringify([
            {
              id: 50,
              receiptNumber: "VTA-000050",
              saleDate: today,
              registeredAt: `${today}T10:00:00Z`,
              currency: "MIXED",
              exchangeRateValue: 60,
              totalOriginalAmount: 216.8,
              totalAmountUsd: 216.8,
              totalVes: 13008,
              paymentCondition: "CASH",
              saleStatus: "CONFIRMED",
              createdByUsername: "admin",
              createdByFullName: "Admin",
              itemsCount: 2,
              cancelledAt: null,
              cancellationReason: null,
            },
          ]),
          { status: 200 },
        );
      }

      return new Response(JSON.stringify({ message: "Not found" }), { status: 404 });
    });

    vi.stubGlobal("fetch", fetchMock);

    const IndexComponent = IndexRoute.options.component!;
    const rootRoute = createRootRoute({
      component: () => (
        <StoreProvider>
          <AuthProvider>
            <Outlet />
            <Toaster />
          </AuthProvider>
        </StoreProvider>
      ),
    });
    const indexRoute = createRoute({
      getParentRoute: () => rootRoute,
      path: "/",
      component: IndexComponent,
    });
    const inventarioRoute = createRoute({
      getParentRoute: () => rootRoute,
      path: "/inventario",
      component: () => <div>Inventario</div>,
    });
    const router = createRouter({
      routeTree: rootRoute.addChildren([indexRoute, inventarioRoute]),
      history: createMemoryHistory({ initialEntries: ["/"] }),
    });
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });

    render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );

    await screen.findByText("Resumen Diario de Caja");
    await screen.findByText("VTA-000050");
    expect(screen.getByText("Efectivo USD")).toBeInTheDocument();
    expect(screen.getByText("Punto de Venta")).toBeInTheDocument();
    expect(screen.getByText(/PRD-01 · Martillo/)).toBeInTheDocument();

    const dateInput = screen.getByLabelText("Fecha de resumen de caja");
    fireEvent.change(dateInput, { target: { value: "2026-12-01" } });

    await waitFor(() => {
      expect(
        fetchMock.mock.calls.some(
          ([url]) => typeof url === "string" && url.includes("/api/cash-summary?date=2026-12-01"),
        ),
      ).toBe(true);
    });
  });
});
