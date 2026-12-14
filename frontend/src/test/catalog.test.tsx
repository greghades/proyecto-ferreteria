import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryHistory, createRootRoute, createRoute, createRouter, RouterProvider } from "@tanstack/react-router";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { Toaster } from "@/components/ui/sonner";
import { AuthProvider } from "@/lib/auth";
import { Route as CatalogRoute } from "@/routes/catalogo";
import { clearStoredToken, setStoredToken, type CategoryDto, type ProductDto, type UnitDto } from "@/services/api";

const mockCategories: CategoryDto[] = [
  { id: 1, name: "General", description: "General" },
  { id: 2, name: "Material eléctrico", description: "Cables" },
];

const mockUnits: UnitDto[] = [
  { id: 1, name: "Unidad", abbreviation: "UND", allowsFraction: false },
  { id: 2, name: "Metro", abbreviation: "m", allowsFraction: true },
];

const mockProducts: ProductDto[] = [
  {
    id: 10,
    categoryId: 2,
    categoryName: "Material eléctrico",
    baseUnitId: 2,
    baseUnitName: "Metro",
    baseUnitAbbreviation: "m",
    baseUnitAllowsFraction: true,
    code: "ALGX800",
    name: "Cable THW #12",
    referenceUnitCostBaseUsd: 1.234567,
    markupPct: 40,
    effectiveMarkupPct: 40,
    salePrice: 1.7284,
    salePriceVes: 103.704,
    offerPriceUsd: 1.5,
    pricePending: false,
    minimumStock: 25,
    currentStock: 40,
    lowStock: false,
    active: true,
    createdAt: "2026-12-06T12:00:00Z",
    updatedAt: "2026-12-06T12:00:00Z",
    units: [],
  },
  {
    id: 11,
    categoryId: 1,
    categoryName: "General",
    baseUnitId: 1,
    baseUnitName: "Unidad",
    baseUnitAbbreviation: "UND",
    baseUnitAllowsFraction: false,
    code: "INT-0001",
    name: "Tornillo sin precio",
    referenceUnitCostBaseUsd: 0,
    markupPct: 40,
    effectiveMarkupPct: null,
    salePrice: 0,
    salePriceVes: 0,
    offerPriceUsd: null,
    pricePending: true,
    minimumStock: 10,
    currentStock: 0,
    lowStock: true,
    active: true,
    createdAt: "2026-12-06T12:00:00Z",
    updatedAt: "2026-12-06T12:00:00Z",
    units: [],
  },
];

function createCatalogFetchMock(role: "ADMIN" | "OPERATOR") {
  const projectedProducts =
    role === "OPERATOR"
      ? mockProducts.map((p) => ({
          ...p,
          referenceUnitCostBaseUsd: null,
          markupPct: null,
          effectiveMarkupPct: null,
        }))
      : mockProducts;

  return vi.fn(async (input: RequestInfo | URL) => {
    const url = String(input);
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
          referenceDate: "2026-12-06",
          source: "MANUAL",
          rateVesPerUsd: 60,
          recordedAt: "2026-12-06T10:00:00Z",
          createdByUserId: 1,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    }
    if (url.endsWith("/api/categories")) {
      return new Response(JSON.stringify(mockCategories), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.endsWith("/api/units")) {
      return new Response(JSON.stringify(mockUnits), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (url.includes("/api/products")) {
      const parsed = new URL(url, "http://localhost:8080");
      const q = parsed.searchParams.get("q")?.toLowerCase() ?? "";
      const categoryId = parsed.searchParams.get("categoryId");
      const pricePending = parsed.searchParams.get("pricePending");
      const lowStock = parsed.searchParams.get("lowStock");

      const filtered = projectedProducts.filter((p) => {
        if (categoryId && p.categoryId !== Number(categoryId)) return false;
        if (pricePending === "true" && !p.pricePending) return false;
        if (lowStock === "true" && !p.lowStock) return false;
        if (q && !p.code.toLowerCase().includes(q) && !p.name.toLowerCase().includes(q)) return false;
        return true;
      });
      return new Response(JSON.stringify(filtered), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }
    return new Response("{}", { status: 404 });
  });
}

function renderCatalogoWithRole(role: "ADMIN" | "OPERATOR") {
  setStoredToken("token-valido");
  const fetchMock = createCatalogFetchMock(role);
  vi.stubGlobal("fetch", fetchMock as unknown as typeof fetch);

  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  const CatalogComponent = CatalogRoute.options.component!;
  const rootRoute = createRootRoute({
    component: () => (
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <CatalogComponent />
          <Toaster />
        </AuthProvider>
      </QueryClientProvider>
    ),
  });
  const indexRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/catalogo",
    component: () => null,
  });
  const router = createRouter({
    routeTree: rootRoute.addChildren([indexRoute]),
    history: createMemoryHistory({ initialEntries: ["/catalogo"] }),
  });

  render(<RouterProvider router={router} />);
  return fetchMock;
}

describe("Catálogo y Buscador Rápido UI", () => {
  afterEach(() => {
    cleanup();
    clearStoredToken();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("oculta columnas de costo/margen y botones CRUD para OPERATOR y muestra badges", async () => {
    renderCatalogoWithRole("OPERATOR");

    await waitFor(() => {
      expect(screen.getByText("Cable THW #12")).toBeInTheDocument();
    });

    expect(screen.getByText("Oferta $")).toBeInTheDocument();
    expect(screen.getByText("Oferta USD")).toBeInTheDocument();
    expect(screen.getByText("Existencia")).toBeInTheDocument();
    expect(screen.getByText("40 m")).toBeInTheDocument();
    expect(screen.getByText("0 UND")).toBeInTheDocument();
    expect(screen.getByText("$1.73")).toBeInTheDocument();
    expect(screen.getByText("$1.50")).toBeInTheDocument();
    expect(screen.getByText(/103[.,]70/)).toBeInTheDocument();
    expect(screen.queryByText(/90[.,]00/)).not.toBeInTheDocument();
    expect(screen.getAllByText("Precio pendiente").length).toBeGreaterThanOrEqual(2);

    expect(screen.queryByText("Costo USD")).not.toBeInTheDocument();
    expect(screen.queryByText("Margen %")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Nuevo producto/i })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Categorías \/ Unidades/i })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Editar/i })).not.toBeInTheDocument();
  });

  it("permite buscar por código/nombre y filtrar por categoría en tiempo real", async () => {
    const fetchMock = renderCatalogoWithRole("OPERATOR");

    await waitFor(() => {
      expect(screen.getByText("Cable THW #12")).toBeInTheDocument();
    });

    const searchInput = screen.getByLabelText("Buscar productos");
    fireEvent.change(searchInput, { target: { value: "ALGX800" } });

    await waitFor(() => {
      expect(screen.queryByText("Tornillo sin precio")).not.toBeInTheDocument();
      expect(screen.getByText("Cable THW #12")).toBeInTheDocument();
    });

    const productCalls = fetchMock.mock.calls.filter(([u]) => String(u).includes("/api/products"));
    expect(productCalls.some(([u]) => String(u).includes("q=ALGX800"))).toBe(true);

    fireEvent.change(searchInput, { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: /Stock bajo/i }));

    await waitFor(() => {
      expect(screen.getByText("Tornillo sin precio")).toBeInTheDocument();
      expect(screen.queryByText("Cable THW #12")).not.toBeInTheDocument();
    });

    const lowStockCalls = fetchMock.mock.calls.filter(([u]) => String(u).includes("lowStock=true"));
    expect(lowStockCalls.length).toBeGreaterThanOrEqual(1);
  });

  it("muestra columnas de costo/margen y modal sin campo Stock inicial para ADMIN", async () => {
    renderCatalogoWithRole("ADMIN");

    await waitFor(() => {
      expect(screen.getByText("Costo USD")).toBeInTheDocument();
    });
    expect(screen.getByText("Margen %")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: /Nuevo producto/i }));

    await waitFor(() => {
      expect(screen.getByText("Nuevo producto", { selector: "h2" })).toBeInTheDocument();
    });
    expect(screen.queryByLabelText(/Stock inicial/i)).not.toBeInTheDocument();
    expect(screen.getByPlaceholderText(/autogenerar INT-XXXX/i)).toBeInTheDocument();
  });

  it("dispara sincronización automática de tasa BCV al abrir la lista de precios", async () => {
    const fetchMock = renderCatalogoWithRole("OPERATOR");

    await waitFor(() => {
      expect(screen.getByText("Cable THW #12")).toBeInTheDocument();
    });

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining("/api/exchange-rates/sync-bcv/auto"),
        expect.objectContaining({ method: "POST" }),
      );
    });
  });

  it("muestra badges Solo enteros vs Permite decimales y bloquea decimales en stock mínimo y presentaciones enteras", async () => {
    const fetchMock = renderCatalogoWithRole("ADMIN");

    await waitFor(() => {
      expect(screen.getByText("Cable THW #12")).toBeInTheDocument();
    });

    // 1. Verificar badges en Categorías / Unidades
    fireEvent.click(screen.getByRole("button", { name: /Categorías \/ Unidades/i }));
    await waitFor(() => {
      expect(screen.getByText("Solo enteros")).toBeInTheDocument();
      expect(screen.getByText("Permite decimales")).toBeInTheDocument();
    });
    fireEvent.click(screen.getByRole("button", { name: "Cerrar" }));

    // 2. Bloqueo de stock mínimo decimal en unidad entera (Unidad UND)
    fireEvent.click(screen.getByRole("button", { name: /Nuevo producto/i }));
    await waitFor(() => {
      expect(screen.getByText("Nuevo producto", { selector: "h2" })).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText("Nombre del producto"), {
      target: { value: "Pintura Galón Test" },
    });
    const minStockInput = screen.getByLabelText("Stock mínimo") as HTMLInputElement;
    expect(minStockInput.step).toBe("1");
    fireEvent.change(minStockInput, { target: { value: "1.5" } });
    fireEvent.click(screen.getByRole("button", { name: "Guardar" }));

    const postProductCalls = (fetchMock.mock.calls as unknown[][]).filter(
      (call) =>
        String(call[0]).endsWith("/api/products") &&
        (call[1] as RequestInit | undefined)?.method === "POST",
    );
    expect(postProductCalls).toHaveLength(0);
    fireEvent.click(screen.getByRole("button", { name: "Cancelar" }));

    // 3. En Editar producto, presentación de unidad entera deshabilita casilla de decimales
    const editButtons = screen.getAllByRole("button", { name: /Editar/i });
    fireEvent.click(editButtons[0]!);
    await waitFor(() => {
      expect(screen.getByText(/Presentaciones \(product_units\)/i)).toBeInTheDocument();
    });
    const presCheckbox = screen.getByLabelText(
      "Permite decimales en presentación",
    ) as HTMLInputElement;
    expect(presCheckbox.disabled).toBe(true);
    expect(presCheckbox.checked).toBe(false);
  });
});
