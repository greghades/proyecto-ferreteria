import { expect, type APIRequestContext, type Page } from "@playwright/test";

export const CREDENTIALS = {
  admin: {
    username: process.env.E2E_ADMIN_USER || "admin",
    password: process.env.E2E_ADMIN_PASS || "Admin123*",
  },
  operator: {
    username: process.env.E2E_OPERATOR_USER || "operador",
    password: process.env.E2E_OPERATOR_PASS || "Operador123*",
  },
} as const;

export async function loginViaUi(page: Page, role: "admin" | "operator") {
  const { username, password } = CREDENTIALS[role];
  await page.goto("/login");
  await page.locator("#login-username").fill(username);
  await page.locator("#login-password").fill(password);
  await page.getByRole("button", { name: "Iniciar sesión" }).click();

  if (role === "admin") {
    await expect(page).toHaveURL(/\/$/);
  } else {
    await expect(page).toHaveURL(/\/catalogo$/);
  }
}

export async function logoutViaUi(page: Page) {
  await page.getByRole("button", { name: /Cerrar sesión/i }).click();
  await expect(page).toHaveURL(/\/login$/);
}

export async function getAuthToken(request: APIRequestContext, role: "admin" | "operator"): Promise<string> {
  const { username, password } = CREDENTIALS[role];
  const resp = await request.post("/api/auth/login", {
    data: { username, password },
  });
  expect(resp.ok(), `Login API falló para ${username}: HTTP ${resp.status()}`).toBeTruthy();
  const body = await resp.json();
  const token = body.token || body.accessToken;
  expect(token, "La respuesta de /api/auth/login no devolvió token JWT").toBeTruthy();
  return token;
}
