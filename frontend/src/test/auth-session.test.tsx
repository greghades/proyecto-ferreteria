import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryHistory, createRootRoute, createRoute, createRouter, RouterProvider } from "@tanstack/react-router";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { AppShell } from "@/components/app/AppShell";
import { Toaster } from "@/components/ui/sonner";
import { AuthProvider } from "@/lib/auth";
import { StoreProvider } from "@/lib/store";
import {
  apiRequest,
  clearStoredToken,
  getStoredToken,
  setStoredToken,
  setUnauthorizedHandler,
} from "@/services/api";

function renderAppShellWithMockFetch(mockFetch: typeof fetch) {
  vi.stubGlobal("fetch", mockFetch);
  const queryClient = new QueryClient();
  const rootRoute = createRootRoute({
    component: () => (
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <StoreProvider>
            <AppShell>
              <div>Contenido protegido</div>
            </AppShell>
            <Toaster />
          </StoreProvider>
        </AuthProvider>
      </QueryClientProvider>
    ),
  });
  const indexRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/",
    component: () => <div>Inicio</div>,
  });
  const loginRoute = createRoute({
    getParentRoute: () => rootRoute,
    path: "/login",
    component: () => <div>Login</div>,
  });
  const router = createRouter({
    routeTree: rootRoute.addChildren([indexRoute, loginRoute]),
    history: createMemoryHistory({ initialEntries: ["/"] }),
  });

  return render(<RouterProvider router={router} />);
}

describe("Sesión JWT, RBAC UI y Tasa USD/VES", () => {
  afterEach(() => {
    cleanup();
    clearStoredToken();
    setUnauthorizedHandler(null);
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("adjunta Bearer token en apiRequest y limpia sesión ante 401", async () => {
    setStoredToken("jwt-de-prueba");
    const onUnauthorized = vi.fn();
    setUnauthorizedHandler(onUnauthorized);

    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ message: "Token expirado" }), {
        status: 401,
        headers: { "Content-Type": "application/json" },
      }),
    );
    vi.stubGlobal("fetch", fetchMock as unknown as typeof fetch);

    await expect(apiRequest("/api/auth/me")).rejects.toThrow("Token expirado");
    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect((init.headers as Record<string, string>)["Authorization"]).toBe("Bearer jwt-de-prueba");
    expect(getStoredToken()).toBeNull();
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it("oculta selector de rol de prueba y bloquea edición de tasa para OPERATOR", async () => {
    setStoredToken("token-operador");
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith("/api/auth/me")) {
        return new Response(
          JSON.stringify({
            id: 2,
            username: "operador",
            fullName: "Operador Mostrador",
            role: "OPERATOR",
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/exchange-rates/current")) {
        return new Response(
          JSON.stringify({
            id: 1,
            referenceDate: "2026-12-06",
            source: "MANUAL",
            rateVesPerUsd: 62.5,
            recordedAt: "2026-12-06T12:00:00Z",
            createdByUserId: 1,
          }),
          { status: 200 },
        );
      }
      return new Response("{}", { status: 404 });
    });

    renderAppShellWithMockFetch(fetchMock as unknown as typeof fetch);

    await waitFor(() => {
      expect(screen.getByText("Operador Mostrador")).toBeInTheDocument();
    });

    expect(screen.queryByRole("group", { name: /selector de rol/i })).not.toBeInTheDocument();
    expect(screen.queryByText(/vista administrador/i)).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /editar tasa/i })).not.toBeInTheDocument();
    expect(screen.getByText("OPERATOR")).toBeInTheDocument();
    expect(screen.getByText("MANUAL")).toBeInTheDocument();
  });

  it("permite a ADMIN abrir el modal de tasa y manejar fallo offline BCV sin bloquear", async () => {
    setStoredToken("token-admin");
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith("/api/auth/me")) {
        return new Response(
          JSON.stringify({
            id: 1,
            username: "admin",
            fullName: "Administrador V&M",
            role: "ADMIN",
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/exchange-rates/current")) {
        return new Response(
          JSON.stringify({
            id: 1,
            referenceDate: "2026-12-06",
            source: "MANUAL",
            rateVesPerUsd: 60.0,
            recordedAt: "2026-12-06T12:00:00Z",
            createdByUserId: 1,
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/exchange-rates/sync-bcv") && init?.method === "POST") {
        return new Response(
          JSON.stringify({
            synced: false,
            offlineFallback: true,
            message: "No se pudo consultar el BCV (modo offline o servicio no disponible).",
            currentRate: {
              id: 1,
              referenceDate: "2026-12-06",
              source: "MANUAL",
              rateVesPerUsd: 60.0,
              recordedAt: "2026-12-06T12:00:00Z",
              createdByUserId: 1,
            },
          }),
          { status: 200 },
        );
      }
      return new Response("{}", { status: 404 });
    });

    renderAppShellWithMockFetch(fetchMock as unknown as typeof fetch);

    const editBtn = await screen.findByRole("button", { name: /editar tasa/i });
    fireEvent.click(editBtn);

    const bcvBtn = await screen.findByRole("button", { name: /consultar bcv/i });
    fireEvent.click(bcvBtn);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining("/api/exchange-rates/sync-bcv"),
        expect.objectContaining({ method: "POST" }),
      );
    });
    expect(screen.getByRole("button", { name: /guardar tasa/i })).toBeInTheDocument();
  });

  it("sincroniza automáticamente la tasa al abrir la app y permite a OPERATOR ver el historial diario en solo lectura", async () => {
    setStoredToken("token-operador");
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith("/api/auth/me")) {
        return new Response(
          JSON.stringify({
            id: 2,
            username: "operador",
            fullName: "Operador Mostrador",
            role: "OPERATOR",
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/exchange-rates/current")) {
        return new Response(
          JSON.stringify({
            id: 1,
            referenceDate: "2026-12-13",
            source: "BCV",
            rateVesPerUsd: 60.0,
            recordedAt: "2026-12-13T12:00:00Z",
            createdByUserId: 1,
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/exchange-rates/sync-bcv/auto") && init?.method === "POST") {
        return new Response(
          JSON.stringify({
            synced: true,
            offlineFallback: false,
            message: "Tasa BCV actualizada automáticamente.",
            currentRate: {
              id: 2,
              referenceDate: "2026-12-14",
              source: "BCV",
              rateVesPerUsd: 64.5,
              recordedAt: "2026-12-14T12:00:00Z",
              createdByUserId: 2,
            },
          }),
          { status: 200 },
        );
      }
      if (url.endsWith("/api/exchange-rates/history")) {
        return new Response(
          JSON.stringify([
            {
              id: 2,
              referenceDate: "2026-12-14",
              source: "BCV",
              rateVesPerUsd: 64.5,
              recordedAt: "2026-12-14T12:00:00Z",
              createdByUserId: 2,
            },
            {
              id: 1,
              referenceDate: "2026-12-13",
              source: "MANUAL",
              rateVesPerUsd: 60.0,
              recordedAt: "2026-12-13T12:00:00Z",
              createdByUserId: 1,
            },
          ]),
          { status: 200 },
        );
      }
      return new Response("{}", { status: 404 });
    });

    renderAppShellWithMockFetch(fetchMock as unknown as typeof fetch);

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining("/api/exchange-rates/sync-bcv/auto"),
        expect.objectContaining({ method: "POST" }),
      );
    });

    await waitFor(() => {
      expect(screen.getByText(/64[.,]50/)).toBeInTheDocument();
    });

    const historyBtn = screen.getByRole("button", { name: /ver historial de tasas/i });
    fireEvent.click(historyBtn);

    await waitFor(() => {
      expect(screen.getByText("2026-12-14")).toBeInTheDocument();
      expect(screen.getByText("2026-12-13")).toBeInTheDocument();
    });
    expect(screen.queryByRole("button", { name: /guardar tasa/i })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /consultar bcv/i })).not.toBeInTheDocument();
  });
});
