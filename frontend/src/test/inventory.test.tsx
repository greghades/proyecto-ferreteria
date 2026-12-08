import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryHistory, createRootRoute, createRoute, createRouter, RouterProvider } from "@tanstack/react-router";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { Toaster } from "@/components/ui/sonner";
import { AuthProvider } from "@/lib/auth";
import { Route as InventoryRoute } from "@/routes/inventario";
import {
  clearStoredToken,
  setStoredToken,
  type InventoryMovementDto,
  type LowStockAlertDto,
  type ProductDto,
} from "@/services/api";

function createInitialProducts(): ProductDto[] {
  return [
    {
      id: 10,
      categoryId: 1,
      categoryName: "General",
      baseUnitId: 1,
      baseUnitName: "Unidad",
      baseUnitAbbreviation: "UND",
      baseUnitAllowsFraction: false,
      code: "INV-01",
      name: "Tornillo 1/4",
      referenceUnitCostBaseUsd: 0.1,
      markupPct: 40,
      effectiveMarkupPct: 40,
      salePrice: 0.14,
      salePriceVes: 8.4,
      offerPriceUsd: null,
      pricePending: false,
      minimumStock: 20,
      currentStock: 5,
      lowStock: true,
      active: true,
      createdAt: "2026-12-08T10:00:00Z",
      updatedAt: "2026-12-08T10:00:00Z",
      units: [
        {
          id: 50,
          unitId: 4,
          unitName: "Caja",
          unitAbbreviation: "CAJ",
          conversionFactorToBase: 100,
          canPurchase: true,
          canSell: true,
          allowsFraction: false,
        },
      ],
    },
    {
      id: 11,
      categoryId: 2,
      categoryName: "Material eléctrico",
      baseUnitId: 2,
      baseUnitName: "Metro",
      baseUnitAbbreviation: "m",
      baseUnitAllowsFraction: true,
      code: "INV-02",
      name: "Cable Duplex",
      referenceUnitCostBaseUsd: 0.5,
      markupPct: 40,
      effectiveMarkupPct: 40,
      salePrice: 0.7,
      salePriceVes: 42,
      offerPriceUsd: null,
      pricePending: false,
      minimumStock: 15,
      currentStock: 0,
      lowStock: true,
      active: true,
      createdAt: "2026-12-08T10:00:00Z",
      updatedAt: "2026-12-08T10:00:00Z",
      units: [],
    },
  ];
}

function createInventoryFetchMock(role: "ADMIN" | "OPERATOR") {
  const products = createInitialProducts();
  const movements: InventoryMovementDto[] = [
    {
      id: 1,
      productId: 10,
      productCode: "INV-01",
      productName: "Tornillo 1/4",
      baseUnitAbbreviation: "UND",
      movementType: "ENTRY",
      referenceType: "MANUAL",
      referenceId: null,
      quantityBaseSigned: 5,
      quantityBefore: 0,
      quantityAfter: 5,
      reason: "Ingreso inicial",
      userId: 1,
      userFullName: "Administrador",
      occurredAt: "2026-12-08T11:00:00Z",
    },
  ];

  return vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = String(input);
    const method = init?.method ?? "GET";

    if (url.endsWith("/api/auth/me")) {
      return new Response(
        JSON.stringify({
          id: role === "ADMIN" ? 1 : 2,
          username: role === "ADMIN" ? "admin" : "operador",
          fullName: role === "ADMIN" ? "Administrador" : "Operador",
          role,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    }
    if (url.endsWith("/api/exchange-rates/current")) {
      return new Response(
        JSON.stringify({
          id: 1,
          referenceDate: "2026-12-08",
          source: "MANUAL",
          rateVesPerUsd: 60,
          recordedAt: "2026-12-08T09:00:00Z",
          createdByUserId: 1,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    }
    if (url.includes("/api/products")) {
      return new Response(JSON.stringify(products), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.endsWith("/api/inventory/low-stock")) {
      const alerts: LowStockAlertDto[] = products
        .filter((p) => p.currentStock <= p.minimumStock)
        .map((p) => ({
          productId: p.id,
          productCode: p.code,
          productName: p.name,
          categoryName: p.categoryName,
          baseUnitAbbreviation: p.baseUnitAbbreviation,
          currentStock: p.currentStock,
          minimumStock: p.minimumStock,
          outOfStock: p.currentStock === 0,
        }));
      return new Response(JSON.stringify(alerts), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.includes("/api/inventory/movements") && method === "GET") {
      return new Response(JSON.stringify(movements), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.endsWith("/api/inventory/movements") && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}")) as {
        productId: number;
        movementType: "ENTRY" | "EXIT" | "ADJUSTMENT";
        productUnitId?: number | null;
        quantity: number;
        reason: string;
      };
      const prod = products.find((p) => p.id === body.productId)!;
      const before = prod.currentStock;
      const factor =
        body.productUnitId != null
          ? (prod.units.find((u) => u.id === body.productUnitId)?.conversionFactorToBase ?? 1)
          : 1;
      const signed =
        body.movementType === "ENTRY"
          ? body.quantity * factor
          : body.movementType === "EXIT"
            ? -(body.quantity * factor)
            : body.quantity - before;
      const after = before + signed;
      prod.currentStock = after;
      prod.lowStock = after <= prod.minimumStock;

      const created: InventoryMovementDto = {
        id: movements.length + 1,
        productId: prod.id,
        productCode: prod.code,
        productName: prod.name,
        baseUnitAbbreviation: prod.baseUnitAbbreviation,
        movementType: body.movementType,
        referenceType: "MANUAL",
        referenceId: null,
        quantityBaseSigned: signed,
        quantityBefore: before,
        quantityAfter: after,
        reason: body.reason,
        userId: 1,
        userFullName: "Administrador",
        occurredAt: "2026-12-08T12:00:00Z",
      };
      movements.unshift(created);
      return new Response(JSON.stringify(created), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }
    return new Response("{}", { status: 404 });
  });
}

function renderInventarioWithRole(role: "ADMIN" | "OPERATOR") {
  setStoredToken("token-valido");
  const fetchMock = createInventoryFetchMock(role);
  vi.stubGlobal("fetch", fetchMock as unknown as typeof fetch);

  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  const InventoryComponent = InventoryRoute.options.component!;
  const rootRoute = createRootRoute({
    component: () => (
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <InventoryComponent />
          <Toaster />
        </AuthProvider>
      </QueryClientProvider>
    ),
  });
  const indexRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/inventario",
    component: () => null,
  });
  const router = createRouter({
    routeTree: rootRoute.addChildren([indexRoute]),
    history: createMemoryHistory({ initialEntries: ["/inventario"] }),
  });

  render(<RouterProvider router={router} />);
  return fetchMock;
}

describe("Inventario y Kardex UI", () => {
  afterEach(() => {
    cleanup();
    clearStoredToken();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("bloquea el acceso a /inventario para OPERATOR sin emitir peticiones de inventario", async () => {
    const fetchMock = renderInventarioWithRole("OPERATOR");

    await waitFor(() => {
      expect(screen.getByText(/Acceso restringido/i)).toBeInTheDocument();
    });

    expect(screen.queryByText(/Kardex de movimientos/i)).not.toBeInTheDocument();
    const invCalls = fetchMock.mock.calls.filter(([u]) => String(u).includes("/api/inventory"));
    expect(invCalls).toHaveLength(0);
  });

  it("mantiene alertas colapsadas por defecto y permite desplegar, filtrar y seleccionar hacia el formulario", async () => {
    renderInventarioWithRole("ADMIN");

    await waitFor(() => {
      expect(screen.getByText(/1 agotado/i)).toBeInTheDocument();
      expect(screen.getByText("+5 UND")).toBeInTheDocument();
    });

    expect(document.body.textContent?.toLowerCase()).not.toContain("calibraci");

    // Colapsado por defecto: no aparece el buscador interno de alertas ni los ítems individuales
    expect(screen.queryByLabelText("Buscar en alertas de stock")).not.toBeInTheDocument();
    expect(screen.queryByText(/0 \/ mín 15 m/i)).not.toBeInTheDocument();

    // Desplegar alertas
    fireEvent.click(screen.getByRole("button", { name: /Ver alertas \(2\)/i }));

    await waitFor(() => {
      expect(screen.getByLabelText("Buscar en alertas de stock")).toBeInTheDocument();
    });

    // Filtrar solo Agotados (0)
    fireEvent.click(screen.getByRole("button", { name: /^Agotados \(1\)$/i }));
    expect(screen.getByText(/0 \/ mín 15 m/i)).toBeInTheDocument();
    expect(screen.queryByText(/5 \/ mín 20 UND/i)).not.toBeInTheDocument();

    // Buscar por texto en alertas y hacer clic para cargar producto en el formulario
    fireEvent.change(screen.getByLabelText("Buscar en alertas de stock"), {
      target: { value: "Duplex" },
    });
    fireEvent.click(screen.getByRole("button", { name: /INV-02.*Cable Duplex/i }));

    await waitFor(() => {
      expect(screen.getByLabelText("Cambiar producto")).toBeInTheDocument();
    });
    expect(screen.queryByLabelText("Buscar producto")).not.toBeInTheDocument();
  });

  it("busca producto por caja de texto, permite cambiarlo y bloquea stock negativo y decimales en UND", async () => {
    const fetchMock = renderInventarioWithRole("ADMIN");

    await waitFor(() => {
      expect(screen.getByLabelText("Buscar producto")).toBeInTheDocument();
    });

    const searchInput = screen.getByLabelText("Buscar producto");
    fireEvent.focus(searchInput);
    fireEvent.change(searchInput, { target: { value: "INV-01" } });

    await waitFor(() => {
      expect(screen.getByRole("option", { name: /INV-01/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole("option", { name: /INV-01/i }));

    await waitFor(() => {
      expect(screen.getByLabelText("Cambiar producto")).toBeInTheDocument();
    });

    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "1.5" } });
    expect(screen.getByRole("alert")).toHaveTextContent(/no admite cantidades fraccionadas/i);

    fireEvent.click(screen.getByRole("button", { name: /^Salida$/i }));
    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "8" } });
    expect(screen.getByRole("alert")).toHaveTextContent(/no puede quedar negativo/i);

    // Botón Cambiar vuelve a mostrar la caja de búsqueda
    fireEvent.click(screen.getByLabelText("Cambiar producto"));
    expect(screen.getByLabelText("Buscar producto")).toBeInTheDocument();

    const postCalls = fetchMock.mock.calls.filter(
      ([u, init]) => String(u).includes("/api/inventory/movements") && init?.method === "POST",
    );
    expect(postCalls).toHaveLength(0);
  });

  it("registra entrada manual válida seleccionando producto con Enter en el buscador y refresca Kardex", async () => {
    renderInventarioWithRole("ADMIN");

    await waitFor(() => {
      expect(screen.getByLabelText("Buscar producto")).toBeInTheDocument();
    });

    const searchInput = screen.getByLabelText("Buscar producto");
    fireEvent.focus(searchInput);
    fireEvent.change(searchInput, { target: { value: "Tornillo" } });

    await waitFor(() => {
      expect(screen.getByRole("option", { name: /INV-01/i })).toBeInTheDocument();
    });

    fireEvent.keyDown(searchInput, { key: "Enter", code: "Enter" });

    await waitFor(() => {
      expect(screen.getByLabelText("Cambiar producto")).toBeInTheDocument();
    });

    fireEvent.change(screen.getByRole("spinbutton"), { target: { value: "25" } });
    fireEvent.change(screen.getByLabelText("Motivo"), { target: { value: "Conteo físico" } });

    fireEvent.click(screen.getByRole("button", { name: /Registrar movimiento/i }));

    await waitFor(() => {
      expect(screen.getByText(/\+25\s*UND/)).toBeInTheDocument();
    });
  });
});
