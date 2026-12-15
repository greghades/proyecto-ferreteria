import { expect, type APIRequestContext } from "@playwright/test";

export async function assertServerHealthy(request: APIRequestContext) {
  const resp = await request.get("/api/health");
  expect(resp.status(), "GET /api/health debe responder 200 OK antes de ejecutar pruebas E2E").toBe(200);
}
