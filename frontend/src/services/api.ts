const TOKEN_STORAGE_KEY = "ferreteria_vm_jwt";

export type UserRoleCode = "ADMIN" | "OPERATOR";

export type AuthUser = {
  id: number;
  username: string;
  fullName: string;
  role: UserRoleCode;
};

export type LoginPayload = {
  username: string;
  password: string;
};

export type LoginResult = {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: AuthUser;
};

export type ExchangeRateSource = "BCV" | "MANUAL";

export type ExchangeRateDto = {
  id: number;
  referenceDate: string;
  source: ExchangeRateSource;
  rateVesPerUsd: number;
  recordedAt: string;
  createdByUserId: number | null;
};

export type BcvSyncResult = {
  synced: boolean;
  offlineFallback: boolean;
  message: string;
  currentRate: ExchangeRateDto | null;
};

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(status: number, message: string, code = "API_ERROR") {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }
}

let unauthorizedHandler: (() => void) | null = null;

export function setUnauthorizedHandler(handler: (() => void) | null) {
  unauthorizedHandler = handler;
}

export function getApiBaseUrl(): string {
  const envUrl = (import.meta.env as Record<string, string | undefined>)["VITE_API_URL"];
  return (envUrl ?? "http://localhost:8080").replace(/\/+$/, "");
}

export function getStoredToken(): string | null {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function setStoredToken(token: string) {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } catch {
    // Ignorar errores de almacenamiento en entornos restringidos
  }
}

export function clearStoredToken() {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // Ignorar errores de almacenamiento en entornos restringidos
  }
}

type RequestOptions = {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  auth?: boolean;
};

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = "GET", body, auth = true } = options;
  const headers: Record<string, string> = {
    Accept: "application/json",
  };

  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  if (auth) {
    const token = getStoredToken();
    if (token) {
      headers["Authorization"] = `Bearer ${token}`;
    }
  }

  let response: Response;
  try {
    const init: RequestInit = { method, headers };
    if (body !== undefined) {
      init.body = JSON.stringify(body);
    }
    response = await fetch(`${getApiBaseUrl()}${path}`, init);
  } catch {
    throw new ApiError(0, "No se pudo conectar con el servidor local (API no disponible).", "NETWORK_ERROR");
  }

  if (response.status === 401 && auth) {
    clearStoredToken();
    unauthorizedHandler?.();
  }

  if (!response.ok) {
    let message = `Error HTTP ${response.status}`;
    let code = "API_ERROR";
    try {
      const payload = (await response.json()) as { message?: string; error?: string };
      if (payload.message) message = payload.message;
      if (payload.error) code = payload.error;
    } catch {
      // Respuesta sin JSON válido
    }
    throw new ApiError(response.status, message, code);
  }

  return (await response.json()) as T;
}

export function loginRequest(payload: LoginPayload): Promise<LoginResult> {
  return apiRequest<LoginResult>("/api/auth/login", {
    method: "POST",
    body: payload,
    auth: false,
  });
}

export function fetchMe(): Promise<AuthUser> {
  return apiRequest<AuthUser>("/api/auth/me");
}

export function fetchCurrentExchangeRate(): Promise<ExchangeRateDto> {
  return apiRequest<ExchangeRateDto>("/api/exchange-rates/current");
}

export function fetchExchangeRateHistory(): Promise<ExchangeRateDto[]> {
  return apiRequest<ExchangeRateDto[]>("/api/exchange-rates/history");
}

export function createManualExchangeRate(
  rateVesPerUsd: number,
  reason?: string,
): Promise<ExchangeRateDto> {
  return apiRequest<ExchangeRateDto>("/api/exchange-rates/manual", {
    method: "POST",
    body: reason ? { rateVesPerUsd, reason } : { rateVesPerUsd },
  });
}

export function syncBcvExchangeRate(): Promise<BcvSyncResult> {
  return apiRequest<BcvSyncResult>("/api/exchange-rates/sync-bcv", {
    method: "POST",
  });
}
