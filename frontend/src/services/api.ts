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

export type DemoAccountDto = {
  role: UserRoleCode;
  label: string;
  username: string;
  password: string;
};

export type DemoConfigDto = {
  demoMode: boolean;
  accounts: DemoAccountDto[];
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
  if (envUrl !== undefined) {
    return envUrl.replace(/\/+$/, "");
  }
  if (import.meta.env.PROD && typeof window !== "undefined") {
    return "";
  }
  return "http://localhost:8080";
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

  if (response.status === 204) {
    return undefined as T;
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

export function fetchDemoConfig(): Promise<DemoConfigDto> {
  return apiRequest<DemoConfigDto>("/api/auth/demo-config", {
    auth: false,
  });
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

export function syncBcvAutoExchangeRate(): Promise<BcvSyncResult> {
  return apiRequest<BcvSyncResult>("/api/exchange-rates/sync-bcv/auto", {
    method: "POST",
  });
}

// --- Catálogo: Categorías, Unidades, Productos y Presentaciones ---

export type CategoryDto = {
  id: number;
  name: string;
  description: string | null;
};

export type CategoryPayload = {
  name: string;
  description?: string | null;
};

export type UnitDto = {
  id: number;
  name: string;
  abbreviation: string;
  allowsFraction: boolean;
};

export type UnitPayload = {
  name: string;
  abbreviation: string;
  allowsFraction: boolean;
};

export type ProductUnitDto = {
  id: number;
  unitId: number;
  unitName: string;
  unitAbbreviation: string;
  conversionFactorToBase: number;
  canPurchase: boolean;
  canSell: boolean;
  allowsFraction: boolean;
};

export type ProductUnitPayload = {
  unitId: number;
  conversionFactorToBase: number;
  canPurchase?: boolean;
  canSell?: boolean;
  allowsFraction?: boolean;
};

export type ProductDto = {
  id: number;
  categoryId: number;
  categoryName: string;
  baseUnitId: number;
  baseUnitName: string;
  baseUnitAbbreviation: string;
  baseUnitAllowsFraction: boolean;
  code: string;
  name: string;
  referenceUnitCostBaseUsd: number | null;
  markupPct: number | null;
  effectiveMarkupPct: number | null;
  salePrice: number;
  salePriceVes: number | null;
  offerPriceUsd: number | null;
  pricePending: boolean;
  minimumStock: number;
  currentStock: number;
  lowStock: boolean;
  active: boolean;
  createdAt: string;
  updatedAt: string;
  units: ProductUnitDto[];
};

export type ProductPayload = {
  categoryId: number;
  baseUnitId: number;
  code?: string | null;
  name: string;
  referenceUnitCostBaseUsd?: number | null;
  markupPct?: number | null;
  salePrice?: number | null;
  offerPriceUsd?: number | null;
  minimumStock?: number | null;
};

export type ProductSearchParams = {
  q?: string;
  categoryId?: number | null;
  pricePending?: boolean | null;
  lowStock?: boolean | null;
  includeInactive?: boolean;
};

export function fetchCategories(): Promise<CategoryDto[]> {
  return apiRequest<CategoryDto[]>("/api/categories");
}

export function createCategory(payload: CategoryPayload): Promise<CategoryDto> {
  return apiRequest<CategoryDto>("/api/categories", {
    method: "POST",
    body: payload,
  });
}

export function updateCategory(id: number, payload: CategoryPayload): Promise<CategoryDto> {
  return apiRequest<CategoryDto>(`/api/categories/${id}`, {
    method: "PUT",
    body: payload,
  });
}

export function fetchUnits(): Promise<UnitDto[]> {
  return apiRequest<UnitDto[]>("/api/units");
}

export function createUnit(payload: UnitPayload): Promise<UnitDto> {
  return apiRequest<UnitDto>("/api/units", {
    method: "POST",
    body: payload,
  });
}

export function updateUnit(id: number, payload: UnitPayload): Promise<UnitDto> {
  return apiRequest<UnitDto>(`/api/units/${id}`, {
    method: "PUT",
    body: payload,
  });
}

export function fetchProducts(params: ProductSearchParams = {}): Promise<ProductDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.categoryId !== undefined && params.categoryId !== null) {
    search.set("categoryId", String(params.categoryId));
  }
  if (params.pricePending !== undefined && params.pricePending !== null) {
    search.set("pricePending", String(params.pricePending));
  }
  if (params.lowStock !== undefined && params.lowStock !== null) {
    search.set("lowStock", String(params.lowStock));
  }
  if (params.includeInactive) {
    search.set("includeInactive", "true");
  }
  const query = search.toString();
  return apiRequest<ProductDto[]>(query ? `/api/products?${query}` : "/api/products");
}

export function fetchProduct(id: number): Promise<ProductDto> {
  return apiRequest<ProductDto>(`/api/products/${id}`);
}

export function createProduct(payload: ProductPayload): Promise<ProductDto> {
  return apiRequest<ProductDto>("/api/products", {
    method: "POST",
    body: payload,
  });
}

export function updateProduct(id: number, payload: ProductPayload): Promise<ProductDto> {
  return apiRequest<ProductDto>(`/api/products/${id}`, {
    method: "PUT",
    body: payload,
  });
}

export function updateProductStatus(id: number, isActive: boolean): Promise<ProductDto> {
  return apiRequest<ProductDto>(`/api/products/${id}/status`, {
    method: "PATCH",
    body: { isActive },
  });
}

export function addProductUnit(productId: number, payload: ProductUnitPayload): Promise<ProductDto> {
  return apiRequest<ProductDto>(`/api/products/${productId}/units`, {
    method: "POST",
    body: payload,
  });
}

export function updateProductUnit(
  productId: number,
  productUnitId: number,
  payload: ProductUnitPayload,
): Promise<ProductDto> {
  return apiRequest<ProductDto>(`/api/products/${productId}/units/${productUnitId}`, {
    method: "PUT",
    body: payload,
  });
}

export function deleteProductUnit(productId: number, productUnitId: number): Promise<void> {
  return apiRequest<void>(`/api/products/${productId}/units/${productUnitId}`, {
    method: "DELETE",
  });
}

// --- Inventario: Existencias, Movimientos Manuales, Kardex y Alertas ---

export type InventoryMovementType = "ENTRY" | "EXIT" | "ADJUSTMENT";

export type InventoryReferenceType = "SALE" | "PURCHASE" | "EXCEL_IMPORT" | "MANUAL" | "CANCELLATION";

export type InventoryMovementDto = {
  id: number;
  productId: number;
  productCode: string;
  productName: string;
  baseUnitAbbreviation: string;
  movementType: InventoryMovementType;
  referenceType: InventoryReferenceType;
  referenceId: number | null;
  quantityBaseSigned: number;
  quantityBefore: number;
  quantityAfter: number;
  reason: string;
  userId: number;
  userFullName: string;
  occurredAt: string;
};

export type ManualMovementPayload = {
  productId: number;
  movementType: InventoryMovementType;
  productUnitId?: number | null;
  quantity: number;
  reason: string;
  note?: string | null;
};

export type LowStockAlertDto = {
  productId: number;
  productCode: string;
  productName: string;
  categoryName: string;
  baseUnitAbbreviation: string;
  currentStock: number;
  minimumStock: number;
  outOfStock: boolean;
};

export type InventoryMovementSearchParams = {
  q?: string;
  productId?: number | null;
  movementType?: InventoryMovementType | null;
  referenceType?: InventoryReferenceType | null;
  from?: string | null;
  to?: string | null;
};

export function fetchInventoryMovements(
  params: InventoryMovementSearchParams = {},
): Promise<InventoryMovementDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.productId !== undefined && params.productId !== null) {
    search.set("productId", String(params.productId));
  }
  if (params.movementType) {
    search.set("movementType", params.movementType);
  }
  if (params.referenceType) {
    search.set("referenceType", params.referenceType);
  }
  if (params.from) {
    search.set("from", params.from);
  }
  if (params.to) {
    search.set("to", params.to);
  }
  const query = search.toString();
  return apiRequest<InventoryMovementDto[]>(
    query ? `/api/inventory/movements?${query}` : "/api/inventory/movements",
  );
}

export function createInventoryMovement(
  payload: ManualMovementPayload,
): Promise<InventoryMovementDto> {
  return apiRequest<InventoryMovementDto>("/api/inventory/movements", {
    method: "POST",
    body: payload,
  });
}

export function fetchLowStockAlerts(): Promise<LowStockAlertDto[]> {
  return apiRequest<LowStockAlertDto[]>("/api/inventory/low-stock");
}

// --- Importación Masiva Excel / CSV ---

export type ImportPreviewRowStatus = "READY" | "READY_PRICE_PENDING" | "SKIPPED_DUPLICATE" | "ERROR";
export type ImportItemStatus = "IMPORTED" | "SKIPPED_DUPLICATE" | "ERROR";

export type ImportPreviewRowDto = {
  rowNumber: number;
  status: ImportPreviewRowStatus;
  rawCode: string | null;
  resolvedCodePreview: string;
  autoGeneratedCode: boolean;
  name: string;
  categoryName: string | null;
  newCategory: boolean;
  baseUnitName: string | null;
  baseUnitAbbreviation: string | null;
  costBaseUsd: number | null;
  markupPct: number | null;
  salePriceUsd: number | null;
  offerPriceUsd: number | null;
  initialStock: number;
  minimumStock: number;
  pricePending: boolean;
  messages: string[];
};

export type ImportPreviewResponse = {
  fileName: string;
  selectedSheet: string;
  availableSheets: string[];
  headerRowNumber: number;
  detectedColumns: Record<string, string>;
  totalRows: number;
  readyCount: number;
  pricePendingCount: number;
  skippedDuplicateCount: number;
  errorCount: number;
  newCategories: string[];
  rows: ImportPreviewRowDto[];
};

export type ImportBatchSummaryDto = {
  id: number;
  fileName: string;
  sheetName: string | null;
  importedByUserId: number;
  importedByFullName: string;
  importedAt: string;
  totalRows: number;
  importedCount: number;
  pricePendingCount: number;
  skippedDuplicateCount: number;
  errorCount: number;
  categoriesCreatedCount: number;
};

export type ImportBatchItemDto = {
  id: number;
  rowNumber: number;
  status: ImportItemStatus;
  rawCode: string | null;
  resolvedCode: string | null;
  productId: number | null;
  productName: string | null;
  categoryName: string | null;
  baseUnitAbbreviation: string | null;
  initialStock: number;
  pricePending: boolean;
  detailMessage: string | null;
};

export type ImportBatchDetailDto = ImportBatchSummaryDto & {
  createdCategories: string[];
  items: ImportBatchItemDto[];
};

async function apiMultipartRequest<T>(path: string, formData: FormData): Promise<T> {
  const headers: Record<string, string> = {
    Accept: "application/json",
  };
  const token = getStoredToken();
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${getApiBaseUrl()}${path}`, {
      method: "POST",
      headers,
      body: formData,
    });
  } catch {
    throw new ApiError(0, "No se pudo conectar con el servidor local (API no disponible).", "NETWORK_ERROR");
  }

  if (response.status === 401) {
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

export async function downloadImportTemplate(format: "xlsx" | "csv"): Promise<void> {
  const headers: Record<string, string> = {};
  const token = getStoredToken();
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${getApiBaseUrl()}/api/imports/template?format=${format}`, {
      method: "GET",
      headers,
    });
  } catch {
    throw new ApiError(0, "No se pudo conectar con el servidor local (API no disponible).", "NETWORK_ERROR");
  }

  if (response.status === 401) {
    clearStoredToken();
    unauthorizedHandler?.();
  }

  if (!response.ok) {
    throw new ApiError(response.status, `No se pudo descargar la plantilla (.${format})`, "API_ERROR");
  }

  const blob = await response.blob();
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = objectUrl;
  anchor.download = `plantilla_productos_ferreteria_vm.${format}`;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(objectUrl);
}

export function previewExcelImport(
  file: File,
  sheetName?: string | null,
): Promise<ImportPreviewResponse> {
  const formData = new FormData();
  formData.append("file", file);
  const query = sheetName && sheetName.trim() ? `?sheetName=${encodeURIComponent(sheetName.trim())}` : "";
  return apiMultipartRequest<ImportPreviewResponse>(`/api/imports/preview${query}`, formData);
}

export function confirmExcelImport(
  file: File,
  sheetName?: string | null,
): Promise<ImportBatchDetailDto> {
  const formData = new FormData();
  formData.append("file", file);
  const query = sheetName && sheetName.trim() ? `?sheetName=${encodeURIComponent(sheetName.trim())}` : "";
  return apiMultipartRequest<ImportBatchDetailDto>(`/api/imports/confirm${query}`, formData);
}

export function fetchImportBatches(): Promise<ImportBatchSummaryDto[]> {
  return apiRequest<ImportBatchSummaryDto[]>("/api/imports/batches");
}

export function fetchImportBatchDetail(id: number): Promise<ImportBatchDetailDto> {
  return apiRequest<ImportBatchDetailDto>(`/api/imports/batches/${id}`);
}

// --- POS de Contado, Métodos de Pago, Anulación y Resumen Diario de Caja ---

export type PaymentMethodDto = {
  id: number;
  name: string;
  currency: "USD" | "VES";
  active: boolean;
};

export type SaleCurrency = "USD" | "VES" | "MIXED";
export type PaymentCondition = "CASH" | "CREDIT";
export type SaleStatus = "CONFIRMED" | "CANCELLED";

export type CreateSaleItemPayload = {
  productId: number;
  productUnitId?: number | null;
  quantity: number;
  negotiatedUnitPriceUsd?: number | null;
};

export type CreateSalePaymentPayload = {
  paymentMethodId: number;
  amount: number;
  reference?: string | null;
};

export type CreateSalePayload = {
  items: CreateSaleItemPayload[];
  payments?: CreateSalePaymentPayload[];
  paymentCondition?: PaymentCondition;
  customerId?: number | null;
  currency?: "USD" | "VES";
  dueDate?: string | null;
};

export type CancelSalePayload = {
  reason: string;
};

export type SaleSummaryDto = {
  id: number;
  receiptNumber: string;
  saleDate: string;
  registeredAt: string;
  currency: SaleCurrency;
  exchangeRateValue: number;
  totalOriginalAmount: number;
  totalAmountUsd: number;
  totalVes: number;
  paymentCondition: PaymentCondition;
  saleStatus: SaleStatus;
  customerId?: number | null;
  customerName?: string | null;
  createdByUsername: string;
  createdByFullName: string;
  itemsCount: number;
  cancelledAt: string | null;
  cancellationReason: string | null;
};

export type SaleItemDto = {
  id: number;
  productId: number;
  productCode: string;
  productName: string;
  productUnitId: number | null;
  unitName: string;
  unitAbbreviation: string;
  quantityEntered: number;
  conversionFactorSnapshot: number;
  quantityBase: number;
  catalogUnitPrice: number;
  negotiatedUnitPrice: number | null;
  effectiveUnitPrice: number;
  offerApplied: boolean;
  authorizedByUsername: string | null;
  historicalUnitCostBaseUsd: number | null;
  effectiveMarkupPct: number | null;
  lineTotal: number;
};

export type SalePaymentDto = {
  id: number;
  paymentMethodId: number;
  paymentMethodName: string;
  currency: "USD" | "VES";
  amount: number;
  exchangeRateValue: number;
  amountReferenceUsd: number;
  paidAt: string;
  reference: string | null;
};

export type SaleDetailDto = {
  id: number;
  receiptNumber: string;
  saleDate: string;
  registeredAt: string;
  currency: SaleCurrency;
  exchangeRateValue: number;
  totalOriginalAmount: number;
  totalAmountUsd: number;
  totalVes: number;
  paidUsd: number;
  changeUsd: number;
  changeVes: number;
  paymentCondition: PaymentCondition;
  saleStatus: SaleStatus;
  customerId?: number | null;
  customerName?: string | null;
  dueDate?: string | null;
  createdByUsername: string;
  createdByFullName: string;
  cancelledAt: string | null;
  cancellationReason: string | null;
  items: SaleItemDto[];
  payments: SalePaymentDto[];
};

export type PaymentMethodSummaryDto = {
  paymentMethodId: number;
  paymentMethodName: string;
  currency: "USD" | "VES";
  paymentCount: number;
  totalOriginalAmount: number;
  totalReferenceUsd: number;
};

export type CashDailySummaryDto = {
  date: string;
  confirmedSalesCount: number;
  cancelledSalesCount: number;
  totalSalesUsd: number;
  totalSalesVes: number;
  totalCollectedUsd: number;
  totalCollectedVes: number;
  totalCollectedReferenceUsd: number;
  collectionsCount: number;
  collectionsCollectedUsd: number;
  collectionsCollectedVes: number;
  byPaymentMethod: PaymentMethodSummaryDto[];
};

export function fetchPaymentMethods(): Promise<PaymentMethodDto[]> {
  return apiRequest<PaymentMethodDto[]>("/api/payment-methods");
}

export function createSale(payload: CreateSalePayload): Promise<SaleDetailDto> {
  return apiRequest<SaleDetailDto>("/api/sales", {
    method: "POST",
    body: payload,
  });
}

export function fetchSales(params: { date?: string; status?: SaleStatus } = {}): Promise<SaleSummaryDto[]> {
  const search = new URLSearchParams();
  if (params.date) {
    search.set("date", params.date);
  }
  if (params.status) {
    search.set("status", params.status);
  }
  const query = search.toString();
  return apiRequest<SaleSummaryDto[]>(`/api/sales${query ? `?${query}` : ""}`);
}

export function fetchSaleDetail(id: number): Promise<SaleDetailDto> {
  return apiRequest<SaleDetailDto>(`/api/sales/${id}`);
}

export function cancelSale(id: number, payload: CancelSalePayload): Promise<SaleDetailDto> {
  return apiRequest<SaleDetailDto>(`/api/sales/${id}/cancel`, {
    method: "POST",
    body: payload,
  });
}

export function fetchCashDailySummary(date?: string): Promise<CashDailySummaryDto> {
  const query = date ? `?date=${encodeURIComponent(date)}` : "";
  return apiRequest<CashDailySummaryDto>(`/api/cash-summary${query}`);
}

export type CustomerDto = {
  id: number;
  name: string;
  documentId: string | null;
  phone: string | null;
  email: string | null;
  address: string | null;
  notes: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
};

export type CustomerPayload = {
  name: string;
  documentId?: string | null;
  phone?: string | null;
  email?: string | null;
  address?: string | null;
  notes?: string | null;
};

export function fetchCustomers(params: { q?: string; includeInactive?: boolean } = {}): Promise<CustomerDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.includeInactive) {
    search.set("includeInactive", "true");
  }
  const query = search.toString();
  return apiRequest<CustomerDto[]>(`/api/customers${query ? `?${query}` : ""}`);
}

export function createCustomer(payload: CustomerPayload): Promise<CustomerDto> {
  return apiRequest<CustomerDto>("/api/customers", {
    method: "POST",
    body: payload,
  });
}

export function updateCustomer(id: number, payload: CustomerPayload): Promise<CustomerDto> {
  return apiRequest<CustomerDto>(`/api/customers/${id}`, {
    method: "PUT",
    body: payload,
  });
}

export function updateCustomerStatus(id: number, active: boolean): Promise<CustomerDto> {
  return apiRequest<CustomerDto>(`/api/customers/${id}/status`, {
    method: "PATCH",
    body: { active },
  });
}

export type AccountReceivableStatus = "UNPAID" | "PARTIALLY_PAID" | "PAID" | "CANCELLED";

export type CustomerPaymentDto = {
  id: number;
  paymentMethodId: number;
  paymentMethodName: string;
  currency: "USD" | "VES";
  amount: number;
  exchangeRateValue: number;
  amountReferenceUsd: number;
  paidAt: string;
  reference: string | null;
  recordedByUsername: string;
  recordedByFullName: string;
};

export type AccountReceivableSummaryDto = {
  id: number;
  saleId: number;
  receiptNumber: string;
  saleDate: string;
  customerId: number;
  customerName: string;
  customerDocumentId: string | null;
  customerPhone: string | null;
  currency: "USD" | "VES";
  originalAmount: number;
  outstandingAmount: number;
  originalAmountUsd: number;
  outstandingAmountUsd: number;
  dueDate: string | null;
  overdue: boolean;
  status: AccountReceivableStatus;
  createdAt: string;
};

export type AccountReceivableDetailDto = AccountReceivableSummaryDto & {
  items: SaleItemDto[];
  payments: CustomerPaymentDto[];
};

export type RegisterCustomerPaymentPayload = {
  paymentMethodId: number;
  amount: number;
  reference?: string | null;
};

export function fetchAccountsReceivable(params: {
  q?: string;
  customerId?: number;
  status?: AccountReceivableStatus;
  currency?: "USD" | "VES";
  overdueOnly?: boolean;
} = {}): Promise<AccountReceivableSummaryDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.customerId != null) {
    search.set("customerId", String(params.customerId));
  }
  if (params.status) {
    search.set("status", params.status);
  }
  if (params.currency) {
    search.set("currency", params.currency);
  }
  if (params.overdueOnly) {
    search.set("overdueOnly", "true");
  }
  const query = search.toString();
  return apiRequest<AccountReceivableSummaryDto[]>(`/api/accounts-receivable${query ? `?${query}` : ""}`);
}

export function fetchAccountReceivableDetail(id: number): Promise<AccountReceivableDetailDto> {
  return apiRequest<AccountReceivableDetailDto>(`/api/accounts-receivable/${id}`);
}

export function registerCustomerPayment(
  id: number,
  payload: RegisterCustomerPaymentPayload,
): Promise<AccountReceivableDetailDto> {
  return apiRequest<AccountReceivableDetailDto>(`/api/accounts-receivable/${id}/payments`, {
    method: "POST",
    body: payload,
  });
}

// --- Slice 7: Proveedores, Compras y Cuentas por Pagar (ADMIN) ---

export type SupplierDto = {
  id: number;
  name: string;
  documentId: string | null;
  contactName: string | null;
  phone: string | null;
  email: string | null;
  address: string | null;
  notes: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
};

export type SupplierPayload = {
  name: string;
  documentId?: string | null;
  contactName?: string | null;
  phone?: string | null;
  email?: string | null;
  address?: string | null;
  notes?: string | null;
};

export function fetchSuppliers(params: { q?: string; includeInactive?: boolean } = {}): Promise<SupplierDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.includeInactive) {
    search.set("includeInactive", "true");
  }
  const query = search.toString();
  return apiRequest<SupplierDto[]>(`/api/suppliers${query ? `?${query}` : ""}`);
}

export function createSupplier(payload: SupplierPayload): Promise<SupplierDto> {
  return apiRequest<SupplierDto>("/api/suppliers", {
    method: "POST",
    body: payload,
  });
}

export function updateSupplier(id: number, payload: SupplierPayload): Promise<SupplierDto> {
  return apiRequest<SupplierDto>(`/api/suppliers/${id}`, {
    method: "PUT",
    body: payload,
  });
}

export function updateSupplierStatus(id: number, active: boolean): Promise<SupplierDto> {
  return apiRequest<SupplierDto>(`/api/suppliers/${id}/status`, {
    method: "PATCH",
    body: { active },
  });
}

export type PurchaseStatus = "DRAFT" | "CONFIRMED" | "CANCELLED";
export type PurchaseCurrency = "USD" | "VES";

export type CreatePurchaseItemPayload = {
  productId: number;
  productUnitId?: number | null;
  quantity: number;
  unitCost: number;
};

export type CreatePurchasePayload = {
  supplierId: number;
  purchaseDate?: string | null;
  supplierReference?: string | null;
  currency: PurchaseCurrency;
  paymentCondition: PaymentCondition;
  updateCatalogCost: boolean;
  dueDate?: string | null;
  notes?: string | null;
  confirmImmediately: boolean;
  paymentMethodId?: number | null;
  items: CreatePurchaseItemPayload[];
};

export type PurchaseItemDto = {
  id: number;
  productId: number;
  productCode: string;
  productName: string;
  productUnitId: number | null;
  unitName: string;
  unitAbbreviation: string;
  quantityEntered: number;
  conversionFactorSnapshot: number;
  quantityBase: number;
  unitCost: number;
  unitCostBaseUsd: number;
  lineTotal: number;
};

export type PurchaseSummaryDto = {
  id: number;
  purchaseNumber: string;
  purchaseDate: string;
  registeredAt: string;
  supplierId: number;
  supplierName: string;
  supplierReference: string | null;
  currency: PurchaseCurrency;
  exchangeRateValue: number;
  totalOriginalAmount: number;
  totalAmountUsd: number;
  paymentCondition: PaymentCondition;
  purchaseStatus: PurchaseStatus;
  updateCatalogCost: boolean;
  dueDate: string | null;
  itemsCount: number;
  confirmedAt: string | null;
  cancelledAt: string | null;
  cancellationReason: string | null;
};

export type PurchaseDetailDto = {
  id: number;
  purchaseNumber: string;
  purchaseDate: string;
  registeredAt: string;
  supplierId: number;
  supplierName: string;
  supplierDocumentId: string | null;
  supplierReference: string | null;
  currency: PurchaseCurrency;
  exchangeRateValue: number;
  exchangeRateSource: string;
  totalOriginalAmount: number;
  totalAmountUsd: number;
  paymentCondition: PaymentCondition;
  purchaseStatus: PurchaseStatus;
  updateCatalogCost: boolean;
  dueDate: string | null;
  createdByFullName: string;
  confirmedByFullName: string | null;
  confirmedAt: string | null;
  cancelledAt: string | null;
  cancellationReason: string | null;
  notes: string | null;
  items: PurchaseItemDto[];
};

export function fetchPurchases(params: {
  q?: string;
  supplierId?: number;
  status?: PurchaseStatus;
} = {}): Promise<PurchaseSummaryDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.supplierId != null) {
    search.set("supplierId", String(params.supplierId));
  }
  if (params.status) {
    search.set("status", params.status);
  }
  const query = search.toString();
  return apiRequest<PurchaseSummaryDto[]>(`/api/purchases${query ? `?${query}` : ""}`);
}

export function fetchPurchaseDetail(id: number): Promise<PurchaseDetailDto> {
  return apiRequest<PurchaseDetailDto>(`/api/purchases/${id}`);
}

export function createPurchase(payload: CreatePurchasePayload): Promise<PurchaseDetailDto> {
  return apiRequest<PurchaseDetailDto>("/api/purchases", {
    method: "POST",
    body: payload,
  });
}

export function updatePurchase(id: number, payload: CreatePurchasePayload): Promise<PurchaseDetailDto> {
  return apiRequest<PurchaseDetailDto>(`/api/purchases/${id}`, {
    method: "PUT",
    body: payload,
  });
}

export function confirmPurchase(id: number, paymentMethodId?: number | null): Promise<PurchaseDetailDto> {
  return apiRequest<PurchaseDetailDto>(`/api/purchases/${id}/confirm`, {
    method: "POST",
    body: paymentMethodId != null ? { paymentMethodId } : {},
  });
}

export function cancelPurchase(id: number, reason: string): Promise<PurchaseDetailDto> {
  return apiRequest<PurchaseDetailDto>(`/api/purchases/${id}/cancel`, {
    method: "POST",
    body: { reason },
  });
}

export type AccountPayableStatus = "UNPAID" | "PARTIALLY_PAID" | "PAID" | "CANCELLED";

export type SupplierPaymentDto = {
  id: number;
  paymentMethodId: number;
  paymentMethodName: string;
  currency: "USD" | "VES";
  amount: number;
  exchangeRateValue: number;
  amountReferenceUsd: number;
  paidAt: string;
  reference: string | null;
  recordedByUsername: string;
  recordedByFullName: string;
};

export type AccountPayableSummaryDto = {
  id: number;
  purchaseId: number;
  purchaseNumber: string;
  supplierReference: string | null;
  purchaseDate: string;
  supplierId: number;
  supplierName: string;
  supplierDocumentId: string | null;
  supplierPhone: string | null;
  currency: "USD" | "VES";
  originalAmount: number;
  outstandingAmount: number;
  originalAmountUsd: number;
  outstandingAmountUsd: number;
  dueDate: string | null;
  overdue: boolean;
  dueSoon: boolean;
  status: AccountPayableStatus;
  createdAt: string;
};

export type AccountPayableDetailDto = AccountPayableSummaryDto & {
  items: PurchaseItemDto[];
  payments: SupplierPaymentDto[];
};

export type RegisterSupplierPaymentPayload = {
  paymentMethodId: number;
  amount: number;
  reference?: string | null;
};

export function fetchAccountsPayable(params: {
  q?: string;
  supplierId?: number;
  status?: AccountPayableStatus;
  currency?: "USD" | "VES";
  overdueOnly?: boolean;
  dueSoonOnly?: boolean;
} = {}): Promise<AccountPayableSummaryDto[]> {
  const search = new URLSearchParams();
  if (params.q && params.q.trim()) {
    search.set("q", params.q.trim());
  }
  if (params.supplierId != null) {
    search.set("supplierId", String(params.supplierId));
  }
  if (params.status) {
    search.set("status", params.status);
  }
  if (params.currency) {
    search.set("currency", params.currency);
  }
  if (params.overdueOnly) {
    search.set("overdueOnly", "true");
  }
  if (params.dueSoonOnly) {
    search.set("dueSoonOnly", "true");
  }
  const query = search.toString();
  return apiRequest<AccountPayableSummaryDto[]>(`/api/accounts-payable${query ? `?${query}` : ""}`);
}

export function fetchAccountPayableDetail(id: number): Promise<AccountPayableDetailDto> {
  return apiRequest<AccountPayableDetailDto>(`/api/accounts-payable/${id}`);
}

export function registerSupplierPayment(
  id: number,
  payload: RegisterSupplierPaymentPayload,
): Promise<AccountPayableDetailDto> {
  return apiRequest<AccountPayableDetailDto>(`/api/accounts-payable/${id}/payments`, {
    method: "POST",
    body: payload,
  });
}

// --- Slice 17: Asistente IA Admin, Monitor WhatsApp y Notificaciones (ADMIN) ---

export type ConversationStatus = "BOT_ACTIVE" | "NEEDS_HUMAN" | "HUMAN_HANDLING" | "CLOSED";
export type MessageSenderRole = "USER" | "ASSISTANT" | "ADMIN" | "SYSTEM";
export type NotificationType = "LOW_STOCK" | "AR_DUE" | "AP_DUE" | "WHATSAPP_ESCALATION" | "SYSTEM";
export type NotificationSeverity = "INFO" | "WARNING" | "CRITICAL";

export type AdminChatResponseDto = {
  reply: string;
  sessionId: string;
};

export type WhatsappConversationDto = {
  id: number;
  remoteJid: string;
  contactName: string | null;
  instanceName: string;
  status: ConversationStatus;
  lastMessagePreview: string | null;
  lastMessageAt: string;
};

export type WhatsappMessageDto = {
  id: number;
  conversationId: number;
  senderRole: MessageSenderRole;
  body: string;
  createdAt: string;
};

export type AdminNotificationDto = {
  id: number;
  type: NotificationType;
  severity: NotificationSeverity;
  title: string;
  message: string;
  referenceId: number | null;
  read: boolean;
  readAt: string | null;
  createdAt: string;
};

export type AdminNotificationsResponseDto = {
  unreadCount: number;
  items: AdminNotificationDto[];
};

export function sendAdminChatMessage(message: string, sessionId?: string): Promise<AdminChatResponseDto> {
  return apiRequest<AdminChatResponseDto>("/api/admin/ai/chat", {
    method: "POST",
    body: { message, sessionId },
  });
}

export function fetchWhatsappConversations(status?: ConversationStatus): Promise<WhatsappConversationDto[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : "";
  return apiRequest<WhatsappConversationDto[]>(`/api/admin/ai/conversations${query}`);
}

export function fetchWhatsappMessages(conversationId: number): Promise<WhatsappMessageDto[]> {
  return apiRequest<WhatsappMessageDto[]>(`/api/admin/ai/conversations/${conversationId}/messages`);
}

export function sendWhatsappHumanReply(conversationId: number, message: string): Promise<WhatsappMessageDto> {
  return apiRequest<WhatsappMessageDto>(`/api/admin/ai/conversations/${conversationId}/reply`, {
    method: "POST",
    body: { message },
  });
}

export function takeOverWhatsappConversation(conversationId: number): Promise<WhatsappConversationDto> {
  return apiRequest<WhatsappConversationDto>(`/api/admin/ai/conversations/${conversationId}/takeover`, {
    method: "POST",
  });
}

export function releaseWhatsappConversation(conversationId: number): Promise<WhatsappConversationDto> {
  return apiRequest<WhatsappConversationDto>(`/api/admin/ai/conversations/${conversationId}/release`, {
    method: "POST",
  });
}

export function closeWhatsappConversation(conversationId: number): Promise<WhatsappConversationDto> {
  return apiRequest<WhatsappConversationDto>(`/api/admin/ai/conversations/${conversationId}/close`, {
    method: "POST",
  });
}

export function fetchAdminNotifications(unreadOnly = false): Promise<AdminNotificationsResponseDto> {
  return apiRequest<AdminNotificationsResponseDto>(`/api/admin/ai/notifications?unreadOnly=${unreadOnly}`);
}

export function markAdminNotificationRead(id: number): Promise<AdminNotificationDto> {
  return apiRequest<AdminNotificationDto>(`/api/admin/ai/notifications/${id}/read`, {
    method: "POST",
  });
}

export function markAllAdminNotificationsRead(): Promise<void> {
  return apiRequest<void>("/api/admin/ai/notifications/read-all", {
    method: "POST",
  });
}
