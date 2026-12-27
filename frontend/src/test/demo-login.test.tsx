import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryHistory, createRootRoute, createRoute, createRouter, RouterProvider } from "@tanstack/react-router";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { AuthProvider } from "@/lib/auth";
import { Route as LoginRoute } from "@/routes/login";
import { clearStoredToken } from "@/services/api";

function renderLoginWithMockFetch(mockFetch: typeof fetch) {
  vi.stubGlobal("fetch", mockFetch);
  const queryClient = new QueryClient();
  const rootRoute = createRootRoute({
    component: () => (
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <div data-testid="app-root">
            <LoginRoute.options.component />
          </div>
        </AuthProvider>
      </QueryClientProvider>
    ),
  });
  const loginRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/login",
    component: LoginRoute.options.component,
  });
  const homeRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/",
    component: () => <div>Dashboard Admin</div>,
  });
  const catalogoRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/catalogo",
    component: () => <div>Catalogo Operador</div>,
  });
  const router = createRouter({
    routeTree: rootRoute.addChildren([loginRoute, homeRoute, catalogoRoute]),
    history: createMemoryHistory({ initialEntries: ["/login"] }),
  });

  return render(<RouterProvider router={router} />);
}

describe("Login Modo Demo", () => {
  afterEach(() => {
    cleanup();
    clearStoredToken();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("oculta la tarjeta de Modo Demo cuando demoMode es false", async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith("/api/auth/demo-config")) {
        return new Response(JSON.stringify({ demoMode: false, accounts: [] }), { status: 200 });
      }
      return new Response("{}", { status: 404 });
    });

    renderLoginWithMockFetch(fetchMock as unknown as typeof fetch);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining("/api/auth/demo-config"),
        expect.anything(),
      );
    });

    expect(screen.queryByText(/modo demo/i)).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /entrar como admin/i })).not.toBeInTheDocument();
  });

  it("oculta la tarjeta de Modo Demo si la consulta a demo-config falla", async () => {
    const fetchMock = vi.fn(async () => {
      throw new Error("Network error");
    });

    renderLoginWithMockFetch(fetchMock as unknown as typeof fetch);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalled();
    });

    expect(screen.queryByText(/modo demo/i)).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /entrar como operador/i })).not.toBeInTheDocument();
  });

  it("muestra accesos rápidos y autentica vía POST /api/auth/login cuando demoMode es true", async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith("/api/auth/demo-config")) {
        return new Response(
          JSON.stringify({
            demoMode: true,
            accounts: [
              { role: "ADMIN", label: "Administrador", username: "admin", password: "Admin123*" },
              { role: "OPERATOR", label: "Operador", username: "operador", password: "Operador123*" },
            ],
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/auth/login") && init?.method === "POST") {
        return new Response(
          JSON.stringify({
            accessToken: "demo-jwt-token",
            tokenType: "Bearer",
            expiresInSeconds: 43200,
            user: {
              id: 1,
              username: "admin",
              fullName: "Administrador V&M",
              role: "ADMIN",
            },
          }),
          { status: 200 },
        );
      }
      return new Response("{}", { status: 404 });
    });

    renderLoginWithMockFetch(fetchMock as unknown as typeof fetch);

    const adminBtn = await screen.findByRole("button", { name: /entrar como admin/i });
    expect(screen.getByRole("button", { name: /entrar como operador/i })).toBeInTheDocument();
    expect(screen.getByText(/modo demo/i)).toBeInTheDocument();

    fireEvent.click(adminBtn);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining("/api/auth/login"),
        expect.objectContaining({
          method: "POST",
          body: JSON.stringify({ username: "admin", password: "Admin123*" }),
        }),
      );
    });
  });
});
