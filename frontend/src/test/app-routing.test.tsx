import { QueryClient } from "@tanstack/react-query";
import { createRouter, rootRouteId } from "@tanstack/react-router";
import { afterEach, describe, expect, it, vi } from "vitest";

import { routeTree } from "@/routeTree.gen";
import { getApiBaseUrl } from "@/services/api";

// Match routes without running loaders or rendering: loaders may need a server or
// network the test run lacks, and jsdom never loads the stylesheets React waits on.
describe("App routing", () => {
  it("matches a page for / instead of falling back to not found", () => {
    const router = createRouter({ routeTree, context: { queryClient: new QueryClient() } });

    const matches = router.matchRoutes("/");

    expect(matches.at(-1)?.routeId).not.toBe(rootRouteId);
  });

  it("matches a page for /login", () => {
    const router = createRouter({ routeTree, context: { queryClient: new QueryClient() } });

    const matches = router.matchRoutes("/login");

    expect(matches.at(-1)?.routeId).toBe("/login");
  });
});

describe("API base URL resolution (same-origin in PROD)", () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it("defaults to localhost:8080 in dev/test when VITE_API_URL is unset", () => {
    vi.stubEnv("PROD", false);
    expect(getApiBaseUrl()).toBe("http://localhost:8080");
  });

  it("uses empty string (same-origin) in PROD when VITE_API_URL is unset", () => {
    vi.stubEnv("PROD", true);
    expect(getApiBaseUrl()).toBe("");
  });

  it("respects explicit VITE_API_URL override", () => {
    vi.stubEnv("PROD", true);
    vi.stubEnv("VITE_API_URL", "http://192.168.1.50:8080/");
    expect(getApiBaseUrl()).toBe("http://192.168.1.50:8080");
  });
});
