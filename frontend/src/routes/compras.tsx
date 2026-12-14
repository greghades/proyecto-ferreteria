import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Trash2,
  Plus,
  CheckCircle2,
  Ban,
  Eye,
  Pencil,
  AlertTriangle,
  ShoppingBag,
  Wallet,
  Truck,
} from "lucide-react";
import { toast } from "sonner";
import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { useAuth } from "@/lib/auth";
import { fmtDate, fmtUsd, fmtVes } from "@/lib/store";
import {
  cancelPurchase,
  confirmPurchase,
  createProduct,
  createPurchase,
  createSupplier,
  fetchAccountPayableDetail,
  fetchAccountsPayable,
  fetchCategories,
  fetchPaymentMethods,
  fetchProducts,
  fetchPurchaseDetail,
  fetchPurchases,
  fetchSuppliers,
  fetchUnits,
  registerSupplierPayment,
  updateSupplier,
  updateSupplierStatus,
  type AccountPayableStatus,
  type PaymentCondition,
  type ProductDto,
  type ProductPayload,
  type PurchaseCurrency,
  type PurchaseStatus,
  type SupplierDto,
} from "@/services/api";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

export const Route = createFileRoute("/compras")({
  head: () =>
    meta(
      "Compras y proveedores",
      "Registro de compras, entrada a inventario, proveedores y cuentas por pagar.",
    ),
  component: () => (
    <AdminOnly>
      <ComprasPage />
    </AdminOnly>
  ),
});

type DraftLine = {
  product: ProductDto;
  productUnitId: number | null;
  unitLabel: string;
  quantity: number;
  unitCost: number;
};

function fmtAmount(currency: "USD" | "VES", amount: number) {
  return currency === "USD" ? fmtUsd(amount) : fmtVes(amount);
}

function purchaseStatusBadge(status: PurchaseStatus) {
  switch (status) {
    case "DRAFT":
      return <Badge variant="secondary">Borrador</Badge>;
    case "CONFIRMED":
      return (
        <Badge variant="outline" className="border-emerald-600 text-emerald-700">
          Confirmada
        </Badge>
      );
    case "CANCELLED":
      return <Badge variant="destructive">Anulada</Badge>;
  }
}

function apStatusBadge(status: AccountPayableStatus, overdue: boolean, dueSoon: boolean) {
  if (overdue && (status === "UNPAID" || status === "PARTIALLY_PAID")) {
    return <Badge variant="destructive">Vencida</Badge>;
  }
  if (dueSoon && (status === "UNPAID" || status === "PARTIALLY_PAID")) {
    return (
      <Badge variant="outline" className="border-amber-600 bg-amber-50 text-amber-800">
        Por vencer
      </Badge>
    );
  }
  switch (status) {
    case "UNPAID":
      return (
        <Badge variant="outline" className="border-amber-500 text-amber-700">
          Pendiente
        </Badge>
      );
    case "PARTIALLY_PAID":
      return <Badge variant="secondary">Abonada</Badge>;
    case "PAID":
      return (
        <Badge variant="outline" className="border-emerald-600 text-emerald-700">
          Pagada
        </Badge>
      );
    case "CANCELLED":
      return <Badge variant="destructive">Anulada</Badge>;
  }
}

function ComprasPage() {
  const queryClient = useQueryClient();
  const { exchangeRate } = useAuth();
  const rate = exchangeRate?.rateVesPerUsd ?? 0;

  const [tab, setTab] = useState<"purchases" | "ap" | "suppliers">("purchases");

  // Nueva compra
  const [supplierId, setSupplierId] = useState<number | "">("");
  const [supplierRef, setSupplierRef] = useState("");
  const [currency, setCurrency] = useState<PurchaseCurrency>("USD");
  const [paymentCondition, setPaymentCondition] = useState<PaymentCondition>("CREDIT");
  const [cashMethodId, setCashMethodId] = useState<number | "">("");
  const [dueDate, setDueDate] = useState("");
  const [updateCatalogCost, setUpdateCatalogCost] = useState(true);
  const [notes, setNotes] = useState("");
  const [lines, setLines] = useState<DraftLine[]>([]);

  // Selector de ítem
  const [prodSearch, setProdSearch] = useState("");
  const [selectedProduct, setSelectedProduct] = useState<ProductDto | null>(null);
  const [selectedUnitId, setSelectedUnitId] = useState<number | "">("");
  const [lineQty, setLineQty] = useState("");
  const [lineCost, setLineCost] = useState("");
  const [quickProdOpen, setQuickProdOpen] = useState(false);
  const [quickProdInitialName, setQuickProdInitialName] = useState("");

  // Listado / detalle / anulación compras
  const [purchaseQ, setPurchaseQ] = useState("");
  const [purchaseStatusFilter, setPurchaseStatusFilter] = useState<PurchaseStatus | "">("");
  const [detailPurchaseId, setDetailPurchaseId] = useState<number | null>(null);
  const [cancelTargetId, setCancelTargetId] = useState<number | null>(null);
  const [cancelReason, setCancelReason] = useState("");

  // Cuentas por Pagar
  const [apQ, setApQ] = useState("");
  const [apStatus, setApStatus] = useState<AccountPayableStatus | "">("");
  const [apCurrency, setApCurrency] = useState<"USD" | "VES" | "">("");
  const [overdueOnly, setOverdueOnly] = useState(false);
  const [dueSoonOnly, setDueSoonOnly] = useState(false);
  const [selectedApId, setSelectedApId] = useState<number | null>(null);
  const [payMethodId, setPayMethodId] = useState<number | "">("");
  const [payAmount, setPayAmount] = useState("");
  const [payRef, setPayRef] = useState("");

  // Proveedores
  const [supQ, setSupQ] = useState("");
  const [supDialogOpen, setSupDialogOpen] = useState(false);
  const [editingSup, setEditingSup] = useState<SupplierDto | null>(null);
  const [supName, setSupName] = useState("");
  const [supDoc, setSupDoc] = useState("");
  const [supContact, setSupContact] = useState("");
  const [supPhone, setSupPhone] = useState("");
  const [supEmail, setSupEmail] = useState("");
  const [supAddress, setSupAddress] = useState("");
  const [supNotes, setSupNotes] = useState("");

  const { data: activeSuppliers = [] } = useQuery({
    queryKey: ["suppliers", "active"],
    queryFn: () => fetchSuppliers({}),
  });

  const { data: allSuppliers = [], isLoading: loadingSuppliers } = useQuery({
    queryKey: ["suppliers", "list", supQ],
    queryFn: () =>
      fetchSuppliers({
        ...(supQ ? { q: supQ } : {}),
        includeInactive: true,
      }),
  });

  const prodTerm = prodSearch.trim();
  const { data: products = [] } = useQuery({
    queryKey: ["products", "compras", prodTerm],
    queryFn: () => fetchProducts({ q: prodTerm }),
    enabled: prodTerm.length > 0 && selectedProduct === null,
  });

  const { data: paymentMethods = [] } = useQuery({
    queryKey: ["payment-methods"],
    queryFn: fetchPaymentMethods,
  });

  const { data: purchases = [], isLoading: loadingPurchases } = useQuery({
    queryKey: ["purchases", purchaseQ, purchaseStatusFilter],
    queryFn: () =>
      fetchPurchases({
        ...(purchaseQ ? { q: purchaseQ } : {}),
        ...(purchaseStatusFilter ? { status: purchaseStatusFilter } : {}),
      }),
  });

  const { data: purchaseDetail } = useQuery({
    queryKey: ["purchases", "detail", detailPurchaseId],
    queryFn: () => fetchPurchaseDetail(detailPurchaseId!),
    enabled: detailPurchaseId !== null,
  });

  const { data: payables = [], isLoading: loadingAp } = useQuery({
    queryKey: ["accounts-payable", apQ, apStatus, apCurrency, overdueOnly, dueSoonOnly],
    queryFn: () =>
      fetchAccountsPayable({
        ...(apQ ? { q: apQ } : {}),
        ...(apStatus ? { status: apStatus } : {}),
        ...(apCurrency ? { currency: apCurrency } : {}),
        overdueOnly,
        dueSoonOnly,
      }),
  });

  const { data: selectedApDetail, isLoading: loadingApDetail } = useQuery({
    queryKey: ["accounts-payable", "detail", selectedApId],
    queryFn: () => fetchAccountPayableDetail(selectedApId!),
    enabled: selectedApId !== null,
  });

  const purchasableUnits = useMemo(
    () => (selectedProduct?.units ?? []).filter((u) => u.canPurchase),
    [selectedProduct],
  );

  const cashCompatibleMethods = useMemo(
    () => paymentMethods.filter((m) => m.currency === currency),
    [paymentMethods, currency],
  );

  const apCompatibleMethods = useMemo(() => {
    if (!selectedApDetail) return [];
    return paymentMethods.filter((m) => m.currency === selectedApDetail.currency);
  }, [paymentMethods, selectedApDetail]);

  const effectiveApMethod = useMemo(() => {
    if (!apCompatibleMethods.length) return undefined;
    return apCompatibleMethods.find((m) => m.id === payMethodId) ?? apCompatibleMethods[0];
  }, [apCompatibleMethods, payMethodId]);

  const draftTotalOriginal = useMemo(
    () => +lines.reduce((acc, l) => acc + l.quantity * l.unitCost, 0).toFixed(4),
    [lines],
  );

  const apKpis = useMemo(() => {
    let pendingUsd = 0;
    let pendingVes = 0;
    let overdueCount = 0;
    let dueSoonCount = 0;
    for (const ap of payables) {
      if (ap.status === "UNPAID" || ap.status === "PARTIALLY_PAID") {
        if (ap.currency === "USD") pendingUsd += ap.outstandingAmount;
        else pendingVes += ap.outstandingAmount;
        if (ap.overdue) overdueCount++;
        if (ap.dueSoon) dueSoonCount++;
      }
    }
    return { pendingUsd, pendingVes, overdueCount, dueSoonCount };
  }, [payables]);

  const invalidatePurchaseAndInventory = () => {
    queryClient.invalidateQueries({ queryKey: ["purchases"] });
    queryClient.invalidateQueries({ queryKey: ["accounts-payable"] });
    queryClient.invalidateQueries({ queryKey: ["products"] });
    queryClient.invalidateQueries({ queryKey: ["inventory-movements"] });
    queryClient.invalidateQueries({ queryKey: ["inventory", "low-stock"] });
  };

  const createPurchaseMutation = useMutation({
    mutationFn: createPurchase,
    onSuccess: (created) => {
      toast.success(
        created.purchaseStatus === "CONFIRMED"
          ? `Compra ${created.purchaseNumber} confirmada e ingresada al inventario`
          : `Borrador ${created.purchaseNumber} guardado`,
      );
      setLines([]);
      setSupplierRef("");
      setDueDate("");
      setNotes("");
      invalidatePurchaseAndInventory();
    },
    onError: (err: Error) => toast.error(err.message || "No se pudo registrar la compra"),
  });

  const confirmMutation = useMutation({
    mutationFn: ({ id, paymentMethodId }: { id: number; paymentMethodId?: number | null }) =>
      confirmPurchase(id, paymentMethodId),
    onSuccess: (confirmed) => {
      toast.success(`Compra ${confirmed.purchaseNumber} confirmada`);
      invalidatePurchaseAndInventory();
    },
    onError: (err: Error) => toast.error(err.message || "No se pudo confirmar la compra"),
  });

  const cancelMutation = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => cancelPurchase(id, reason),
    onSuccess: (cancelled) => {
      toast.success(`Compra ${cancelled.purchaseNumber} anulada`);
      setCancelTargetId(null);
      setCancelReason("");
      invalidatePurchaseAndInventory();
    },
    onError: (err: Error) => toast.error(err.message || "No se pudo anular la compra"),
  });

  const registerApPaymentMutation = useMutation({
    mutationFn: ({
      id,
      paymentMethodId,
      amount,
      reference,
    }: {
      id: number;
      paymentMethodId: number;
      amount: number;
      reference: string | null;
    }) => registerSupplierPayment(id, { paymentMethodId, amount, reference }),
    onSuccess: (updated) => {
      toast.success(
        updated.status === "PAID"
          ? `Cuenta ${updated.purchaseNumber} pagada en su totalidad`
          : `Abono registrado en ${updated.purchaseNumber}`,
      );
      setPayAmount("");
      setPayRef("");
      queryClient.invalidateQueries({ queryKey: ["accounts-payable"] });
    },
    onError: (err: Error) => toast.error(err.message || "No se pudo registrar el abono"),
  });

  const saveSupplierMutation = useMutation({
    mutationFn: (payload: {
      id?: number;
      name: string;
      documentId: string | null;
      contactName: string | null;
      phone: string | null;
      email: string | null;
      address: string | null;
      notes: string | null;
    }) => (payload.id ? updateSupplier(payload.id, payload) : createSupplier(payload)),
    onSuccess: (saved) => {
      toast.success(`Proveedor "${saved.name}" guardado`);
      setSupDialogOpen(false);
      queryClient.invalidateQueries({ queryKey: ["suppliers"] });
    },
    onError: (err: Error) => toast.error(err.message || "No se pudo guardar el proveedor"),
  });

  const toggleSupplierStatusMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) =>
      updateSupplierStatus(id, active),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["suppliers"] }),
    onError: (err: Error) => toast.error(err.message || "No se pudo cambiar el estado"),
  });

  const selectedUnitObj =
    selectedUnitId !== ""
      ? purchasableUnits.find((u) => u.id === selectedUnitId)
      : undefined;
  const lineAllowsFraction = selectedUnitObj
    ? selectedUnitObj.allowsFraction
    : (selectedProduct?.baseUnitAllowsFraction ?? false);

  const handleAddLine = () => {
    if (!selectedProduct) {
      toast.error("Selecciona un producto");
      return;
    }
    const q = Number(lineQty);
    const c = Number(lineCost);
    if (!(q > 0) || Number.isNaN(q) || !(c > 0) || Number.isNaN(c)) {
      toast.error("Ingresa cantidad y costo unitario válidos mayores a cero");
      return;
    }
    const unitObj =
      selectedUnitId !== ""
        ? purchasableUnits.find((u) => u.id === selectedUnitId)
        : undefined;
    const unitLabel = unitObj
      ? `${unitObj.unitName} (×${unitObj.conversionFactorToBase})`
      : selectedProduct.baseUnitAbbreviation;
    const allowsFraction = unitObj
      ? unitObj.allowsFraction
      : selectedProduct.baseUnitAllowsFraction;
    if (!allowsFraction && !Number.isInteger(q)) {
      toast.error(`La unidad "${unitLabel}" solo admite cantidades enteras (sin decimales)`);
      return;
    }

    setLines((prev) => [
      ...prev.filter(
        (l) =>
          !(
            l.product.id === selectedProduct.id &&
            l.productUnitId === (unitObj?.id ?? null)
          ),
      ),
      {
        product: selectedProduct,
        productUnitId: unitObj?.id ?? null,
        unitLabel,
        quantity: +q.toFixed(4),
        unitCost: +c.toFixed(4),
      },
    ]);
    setSelectedProduct(null);
    setProdSearch("");
    setSelectedUnitId("");
    setLineQty("");
    setLineCost("");
  };

  const handleSubmitPurchase = (confirmImmediately: boolean) => {
    if (!supplierId) {
      toast.error("Selecciona un proveedor");
      return;
    }
    if (!lines.length) {
      toast.error("Agrega al menos un producto a la compra");
      return;
    }
    if (paymentCondition === "CREDIT" && !dueDate) {
      toast.error("La fecha de vencimiento es obligatoria para compras a crédito (CxP)");
      return;
    }
    createPurchaseMutation.mutate({
      supplierId: Number(supplierId),
      supplierReference: supplierRef.trim() || null,
      currency,
      paymentCondition,
      updateCatalogCost,
      dueDate: dueDate || null,
      notes: notes.trim() || null,
      confirmImmediately,
      paymentMethodId:
        confirmImmediately && paymentCondition === "CASH" && cashMethodId !== ""
          ? Number(cashMethodId)
          : null,
      items: lines.map((l) => ({
        productId: l.product.id,
        productUnitId: l.productUnitId,
        quantity: l.quantity,
        unitCost: l.unitCost,
      })),
    });
  };

  const openSupplierDialog = (supplier?: SupplierDto) => {
    setEditingSup(supplier ?? null);
    setSupName(supplier?.name ?? "");
    setSupDoc(supplier?.documentId ?? "");
    setSupContact(supplier?.contactName ?? "");
    setSupPhone(supplier?.phone ?? "");
    setSupEmail(supplier?.email ?? "");
    setSupAddress(supplier?.address ?? "");
    setSupNotes(supplier?.notes ?? "");
    setSupDialogOpen(true);
  };

  const handleSubmitApPayment = () => {
    if (!selectedApDetail || !effectiveApMethod) return;
    const n = Number(payAmount);
    if (!(n > 0) || Number.isNaN(n)) {
      toast.error("Ingresa un monto válido mayor a cero");
      return;
    }
    if (n > selectedApDetail.outstandingAmount) {
      toast.error("El abono supera el saldo pendiente");
      return;
    }
    registerApPaymentMutation.mutate({
      id: selectedApDetail.id,
      paymentMethodId: effectiveApMethod.id,
      amount: +n.toFixed(4),
      reference: payRef.trim() || null,
    });
  };

  return (
    <>
      <PageHeader
        title="Compras y proveedores"
        subtitle="Ingreso de mercancía al inventario, cuentas por pagar y alertas de vencimiento."
      >
        <div className="flex flex-wrap gap-2">
          <Button
            variant={tab === "purchases" ? "default" : "outline"}
            onClick={() => setTab("purchases")}
          >
            <ShoppingBag className="mr-1.5 size-4" />
            Compras
          </Button>
          <Button
            variant={tab === "ap" ? "default" : "outline"}
            onClick={() => setTab("ap")}
          >
            <Wallet className="mr-1.5 size-4" />
            Cuentas por Pagar
            {apKpis.overdueCount + apKpis.dueSoonCount > 0 && (
              <Badge variant="destructive" className="ml-1.5 px-1.5 py-0 text-[10px]">
                {apKpis.overdueCount + apKpis.dueSoonCount}
              </Badge>
            )}
          </Button>
          <Button
            variant={tab === "suppliers" ? "default" : "outline"}
            onClick={() => setTab("suppliers")}
          >
            <Truck className="mr-1.5 size-4" />
            Proveedores
          </Button>
        </div>
      </PageHeader>

      {tab === "purchases" && (
        <div className="space-y-6">
          <Card>
            <CardHeader>
              <CardTitle className="text-base">Registrar compra</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4 text-sm">
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                <div>
                  <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-supplier">
                    Proveedor *
                  </label>
                  <select
                    id="cmp-supplier"
                    aria-label="Proveedor"
                    className="h-9 w-full rounded-md border border-input bg-card px-3"
                    value={supplierId}
                    onChange={(e) => setSupplierId(e.target.value ? Number(e.target.value) : "")}
                  >
                    <option value="">Seleccionar proveedor...</option>
                    {activeSuppliers.map((s) => (
                      <option key={s.id} value={s.id}>
                        {s.name}
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-ref">
                    N° factura / referencia
                  </label>
                  <Input
                    id="cmp-ref"
                    placeholder="Ej. FAC-00123"
                    value={supplierRef}
                    onChange={(e) => setSupplierRef(e.target.value)}
                  />
                </div>

                <div>
                  <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-currency">
                    Moneda de compra
                  </label>
                  <select
                    id="cmp-currency"
                    aria-label="Moneda de compra"
                    className="h-9 w-full rounded-md border border-input bg-card px-3"
                    value={currency}
                    onChange={(e) => {
                      setCurrency(e.target.value as PurchaseCurrency);
                      setCashMethodId("");
                    }}
                  >
                    <option value="USD">USD (Dólares)</option>
                    <option value="VES">VES (Bolívares)</option>
                  </select>
                </div>

                <div>
                  <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-cond">
                    Condición de pago
                  </label>
                  <select
                    id="cmp-cond"
                    aria-label="Condición de pago"
                    className="h-9 w-full rounded-md border border-input bg-card px-3"
                    value={paymentCondition}
                    onChange={(e) => setPaymentCondition(e.target.value as PaymentCondition)}
                  >
                    <option value="CREDIT">Crédito (CxP)</option>
                    <option value="CASH">Contado</option>
                  </select>
                </div>
              </div>

              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {paymentCondition === "CREDIT" ? (
                  <div>
                    <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-due">
                      Fecha de vencimiento *
                    </label>
                    <Input
                      id="cmp-due"
                      type="date"
                      aria-label="Fecha de vencimiento"
                      value={dueDate}
                      onChange={(e) => setDueDate(e.target.value)}
                      required
                    />
                  </div>
                ) : (
                  <div>
                    <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-cash-pm">
                      Método de pago inmediato (opcional)
                    </label>
                    <select
                      id="cmp-cash-pm"
                      aria-label="Método de pago inmediato"
                      className="h-9 w-full rounded-md border border-input bg-card px-3"
                      value={cashMethodId}
                      onChange={(e) =>
                        setCashMethodId(e.target.value ? Number(e.target.value) : "")
                      }
                    >
                      <option value="">Dejar pendiente en CxP...</option>
                      {cashCompatibleMethods.map((m) => (
                        <option key={m.id} value={m.id}>
                          {m.name} ({m.currency})
                        </option>
                      ))}
                    </select>
                  </div>
                )}

                <div className="sm:col-span-2">
                  <label className="mb-1 block text-xs text-muted-foreground" htmlFor="cmp-notes">
                    Notas
                  </label>
                  <Input
                    id="cmp-notes"
                    placeholder="Observaciones de la compra..."
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                  />
                </div>
              </div>

              <div className="rounded-md border p-3 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="text-xs font-medium text-muted-foreground">
                    Agregar productos a la compra
                  </span>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => {
                      setQuickProdInitialName(selectedProduct ? "" : prodTerm);
                      setQuickProdOpen(true);
                    }}
                  >
                    <Plus className="mr-1 size-3.5" />
                    Nuevo producto
                  </Button>
                </div>
                <div className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_150px_100px_120px_auto]">
                  <div className="relative">
                    <Input
                      placeholder="Buscar producto por código o nombre…"
                      value={prodSearch}
                      onChange={(e) => {
                        setProdSearch(e.target.value);
                        setSelectedProduct(null);
                        setSelectedUnitId("");
                      }}
                      aria-label="Buscar producto"
                    />
                    {prodTerm.length > 0 && !selectedProduct && (
                      <div className="absolute z-20 mt-1 max-h-64 w-full overflow-y-auto rounded-md border bg-popover shadow-md">
                        {products.length === 0 ? (
                          <div className="space-y-2 px-3 py-2.5 text-xs">
                            <p className="text-muted-foreground">
                              Sin resultados para &ldquo;{prodTerm}&rdquo;
                            </p>
                            <Button
                              type="button"
                              size="sm"
                              variant="secondary"
                              className="h-7 w-full justify-start text-xs"
                              onClick={() => {
                                setQuickProdInitialName(prodTerm);
                                setQuickProdOpen(true);
                              }}
                            >
                              <Plus className="mr-1 size-3.5" />
                              Crear &ldquo;{prodTerm}&rdquo; en catálogo
                            </Button>
                          </div>
                        ) : (
                          products.slice(0, 10).map((p) => (
                            <button
                              key={p.id}
                              type="button"
                              className="flex w-full items-center justify-between px-3 py-2 text-left text-xs hover:bg-muted"
                              onClick={() => {
                                setSelectedProduct(p);
                                setProdSearch(`${p.code} — ${p.name}`);
                                setSelectedUnitId("");
                                const baseCost = p.referenceUnitCostBaseUsd ?? 0;
                                const defaultCost =
                                  currency === "USD"
                                    ? baseCost
                                    : +(baseCost * rate).toFixed(2);
                                setLineCost(defaultCost > 0 ? String(defaultCost) : "");
                              }}
                            >
                              <span className="font-medium">
                                {p.code} — {p.name}
                              </span>
                              <span className="text-muted-foreground tabular-nums">
                                Stock: {p.currentStock} {p.baseUnitAbbreviation}
                              </span>
                            </button>
                          ))
                        )}
                      </div>
                    )}
                  </div>

                  <select
                    aria-label="Presentación"
                    className="h-9 rounded-md border border-input bg-card px-3"
                    value={selectedUnitId}
                    onChange={(e) =>
                      setSelectedUnitId(e.target.value ? Number(e.target.value) : "")
                    }
                    disabled={!selectedProduct}
                  >
                    <option value="">
                      {selectedProduct?.baseUnitAbbreviation ?? "Unidad base"}
                    </option>
                    {purchasableUnits.map((u) => (
                      <option key={u.id} value={u.id}>
                        {u.unitName} (×{u.conversionFactorToBase})
                      </option>
                    ))}
                  </select>

                  <Input
                    type="number"
                    step={lineAllowsFraction ? "0.01" : "1"}
                    min={lineAllowsFraction ? "0.01" : "1"}
                    placeholder={selectedProduct && !lineAllowsFraction ? "Cant. (enteros)" : "Cant."}
                    value={lineQty}
                    onChange={(e) => setLineQty(e.target.value)}
                    aria-label="Cantidad compra"
                  />
                  <Input
                    type="number"
                    step="0.01"
                    placeholder={`Costo ${currency}`}
                    value={lineCost}
                    onChange={(e) => setLineCost(e.target.value)}
                    aria-label="Costo unitario"
                  />
                  <Button type="button" onClick={handleAddLine}>
                    Agregar
                  </Button>
                </div>
                {selectedProduct && (
                  <p className="text-xs text-muted-foreground">
                    Unidad seleccionada:{" "}
                    <span className="font-medium">
                      {lineAllowsFraction ? "Permite decimales" : "Solo enteros"}
                    </span>
                  </p>
                )}

                {lines.length > 0 && (
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Producto</TableHead>
                        <TableHead>Unidad</TableHead>
                        <TableHead className="text-right">Cantidad</TableHead>
                        <TableHead className="text-right">Costo unit. ({currency})</TableHead>
                        <TableHead className="text-right">Subtotal ({currency})</TableHead>
                        <TableHead />
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {lines.map((l) => (
                        <TableRow key={`${l.product.id}-${l.productUnitId ?? "base"}`}>
                          <TableCell>{l.product.name}</TableCell>
                          <TableCell className="text-xs">{l.unitLabel}</TableCell>
                          <TableCell className="text-right tabular-nums">{l.quantity}</TableCell>
                          <TableCell className="text-right tabular-nums">
                            {fmtAmount(currency, l.unitCost)}
                          </TableCell>
                          <TableCell className="text-right font-medium tabular-nums">
                            {fmtAmount(currency, l.quantity * l.unitCost)}
                          </TableCell>
                          <TableCell className="text-right">
                            <Button
                              size="icon"
                              variant="ghost"
                              aria-label="Quitar ítem"
                              onClick={() =>
                                setLines((prev) =>
                                  prev.filter(
                                    (x) =>
                                      !(
                                        x.product.id === l.product.id &&
                                        x.productUnitId === l.productUnitId
                                      ),
                                  ),
                                )
                              }
                            >
                              <Trash2 className="size-4" />
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                )}
              </div>

              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  className="size-4 accent-primary"
                  checked={updateCatalogCost}
                  onChange={(e) => setUpdateCatalogCost(e.target.checked)}
                />
                Actualizar costo de compra en catálogo y recalcular precio de venta según margen
              </label>

              <div className="flex flex-wrap items-center justify-between gap-3 border-t pt-3">
                <span className="text-base font-semibold tabular-nums">
                  Total: {fmtAmount(currency, draftTotalOriginal)}
                  {currency === "VES" && rate > 0 && (
                    <span className="ml-2 text-xs font-normal text-muted-foreground">
                      (Ref. {fmtUsd(draftTotalOriginal / rate)})
                    </span>
                  )}
                </span>
                <div className="flex gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    disabled={createPurchaseMutation.isPending}
                    onClick={() => handleSubmitPurchase(false)}
                  >
                    Guardar borrador
                  </Button>
                  <Button
                    type="button"
                    disabled={createPurchaseMutation.isPending}
                    onClick={() => handleSubmitPurchase(true)}
                  >
                    Confirmar compra
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <div className="flex flex-wrap items-center justify-between gap-3">
                <CardTitle className="text-base">Historial de compras</CardTitle>
                <div className="flex flex-wrap gap-2">
                  <Input
                    placeholder="Buscar por número, factura o proveedor..."
                    value={purchaseQ}
                    onChange={(e) => setPurchaseQ(e.target.value)}
                    className="w-64"
                    aria-label="Buscar compras"
                  />
                  <select
                    aria-label="Filtrar estado de compra"
                    className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                    value={purchaseStatusFilter}
                    onChange={(e) =>
                      setPurchaseStatusFilter(e.target.value as PurchaseStatus | "")
                    }
                  >
                    <option value="">Todos los estados</option>
                    <option value="DRAFT">Borrador</option>
                    <option value="CONFIRMED">Confirmada</option>
                    <option value="CANCELLED">Anulada</option>
                  </select>
                </div>
              </div>
            </CardHeader>
            <CardContent>
              {loadingPurchases ? (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  Cargando compras...
                </p>
              ) : purchases.length === 0 ? (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  No hay compras registradas.
                </p>
              ) : (
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Número</TableHead>
                      <TableHead>Proveedor</TableHead>
                      <TableHead>Ref.</TableHead>
                      <TableHead>Condición</TableHead>
                      <TableHead className="text-right">Tasa del día</TableHead>
                      <TableHead className="text-right">Total</TableHead>
                      <TableHead>Estado</TableHead>
                      <TableHead className="text-right">Acciones</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {purchases.map((p) => (
                      <TableRow key={p.id}>
                        <TableCell className="font-mono text-xs">{p.purchaseNumber}</TableCell>
                        <TableCell>{p.supplierName}</TableCell>
                        <TableCell className="text-xs">{p.supplierReference ?? "—"}</TableCell>
                        <TableCell className="text-xs">
                          {p.paymentCondition === "CREDIT" ? "Crédito" : "Contado"} ({p.currency})
                        </TableCell>
                        <TableCell className="text-right text-xs tabular-nums text-muted-foreground">
                          {fmtVes(p.exchangeRateValue)}
                        </TableCell>
                        <TableCell className="text-right font-medium tabular-nums">
                          {fmtAmount(p.currency, p.totalOriginalAmount)}
                        </TableCell>
                        <TableCell>{purchaseStatusBadge(p.purchaseStatus)}</TableCell>
                        <TableCell className="text-right">
                          <div className="flex justify-end gap-1.5">
                            <Button
                              size="sm"
                              variant="outline"
                              onClick={() => setDetailPurchaseId(p.id)}
                            >
                              <Eye className="mr-1 size-3.5" />
                              Ver
                            </Button>
                            {p.purchaseStatus === "DRAFT" && (
                              <Button
                                size="sm"
                                onClick={() => confirmMutation.mutate({ id: p.id })}
                                disabled={confirmMutation.isPending}
                              >
                                <CheckCircle2 className="mr-1 size-3.5" />
                                Confirmar
                              </Button>
                            )}
                            {p.purchaseStatus !== "CANCELLED" && (
                              <Button
                                size="sm"
                                variant="destructive"
                                onClick={() => setCancelTargetId(p.id)}
                              >
                                <Ban className="mr-1 size-3.5" />
                                Anular
                              </Button>
                            )}
                          </div>
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              )}
            </CardContent>
          </Card>
        </div>
      )}

      {tab === "ap" && (
        <div className="space-y-4">
          {(apKpis.overdueCount > 0 || apKpis.dueSoonCount > 0) && (
            <div className="flex items-center gap-2 rounded-md border border-amber-400 bg-amber-50 p-3 text-sm text-amber-900">
              <AlertTriangle className="size-4 shrink-0 text-amber-700" />
              <span>
                Alertas de vencimiento:{" "}
                <strong>{apKpis.overdueCount} vencida(s)</strong> y{" "}
                <strong>{apKpis.dueSoonCount} próxima(s) a vencer</strong> (en los próximos 7
                días).
              </span>
            </div>
          )}

          <div className="grid gap-4 md:grid-cols-4">
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Por pagar (USD)
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums">{fmtUsd(apKpis.pendingUsd)}</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Por pagar (VES)
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums">{fmtVes(apKpis.pendingVes)}</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Vencidas
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums text-destructive">
                  {apKpis.overdueCount}
                </p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Próximas a vencer (≤ 7d)
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums text-amber-600">
                  {apKpis.dueSoonCount}
                </p>
              </CardContent>
            </Card>
          </div>

          <Card>
            <CardHeader>
              <div className="flex flex-wrap items-center gap-3">
                <Input
                  placeholder="Buscar por proveedor, compra o factura..."
                  value={apQ}
                  onChange={(e) => setApQ(e.target.value)}
                  className="max-w-xs"
                  aria-label="Buscar cuentas por pagar"
                />
                <select
                  aria-label="Filtrar estado CxP"
                  className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                  value={apStatus}
                  onChange={(e) => setApStatus(e.target.value as AccountPayableStatus | "")}
                >
                  <option value="">Todos los estados</option>
                  <option value="UNPAID">Pendiente</option>
                  <option value="PARTIALLY_PAID">Abonada</option>
                  <option value="PAID">Pagada</option>
                  <option value="CANCELLED">Anulada</option>
                </select>
                <select
                  aria-label="Filtrar moneda CxP"
                  className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                  value={apCurrency}
                  onChange={(e) => setApCurrency(e.target.value as "USD" | "VES" | "")}
                >
                  <option value="">Todas las monedas</option>
                  <option value="USD">USD</option>
                  <option value="VES">VES</option>
                </select>
                <label className="flex items-center gap-1.5 text-sm">
                  <input
                    type="checkbox"
                    checked={overdueOnly}
                    onChange={(e) => setOverdueOnly(e.target.checked)}
                  />
                  Solo vencidas
                </label>
                <label className="flex items-center gap-1.5 text-sm">
                  <input
                    type="checkbox"
                    checked={dueSoonOnly}
                    onChange={(e) => setDueSoonOnly(e.target.checked)}
                  />
                  Próximas a vencer
                </label>
              </div>
            </CardHeader>
            <CardContent>
              {loadingAp ? (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  Cargando cuentas por pagar...
                </p>
              ) : payables.length === 0 ? (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  No se encontraron cuentas por pagar.
                </p>
              ) : (
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Compra</TableHead>
                      <TableHead>Proveedor</TableHead>
                      <TableHead>Vencimiento</TableHead>
                      <TableHead>Moneda</TableHead>
                      <TableHead className="text-right">Original</TableHead>
                      <TableHead className="text-right">Pendiente</TableHead>
                      <TableHead>Estado</TableHead>
                      <TableHead className="text-right">Acciones</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {payables.map((ap) => (
                      <TableRow key={ap.id}>
                        <TableCell className="font-mono text-xs">
                          {ap.purchaseNumber}
                          {ap.supplierReference && (
                            <span className="block text-[11px] text-muted-foreground">
                              {ap.supplierReference}
                            </span>
                          )}
                        </TableCell>
                        <TableCell className="font-medium">{ap.supplierName}</TableCell>
                        <TableCell className="text-xs">{ap.dueDate ?? "Sin fecha"}</TableCell>
                        <TableCell>
                          <Badge variant="outline">{ap.currency}</Badge>
                        </TableCell>
                        <TableCell className="text-right tabular-nums">
                          {fmtAmount(ap.currency, ap.originalAmount)}
                        </TableCell>
                        <TableCell className="text-right font-semibold tabular-nums">
                          {fmtAmount(ap.currency, ap.outstandingAmount)}
                        </TableCell>
                        <TableCell>
                          {apStatusBadge(ap.status, ap.overdue, ap.dueSoon)}
                        </TableCell>
                        <TableCell className="text-right">
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => {
                              setSelectedApId(ap.id);
                              setPayMethodId("");
                              setPayAmount("");
                              setPayRef("");
                            }}
                          >
                            <Eye className="mr-1 size-3.5" />
                            {ap.status === "UNPAID" || ap.status === "PARTIALLY_PAID"
                              ? "Ver / Abonar"
                              : "Ver"}
                          </Button>
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              )}
            </CardContent>
          </Card>
        </div>
      )}

      {tab === "suppliers" && (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <Input
                placeholder="Buscar proveedor por nombre, RIF o contacto..."
                value={supQ}
                onChange={(e) => setSupQ(e.target.value)}
                className="max-w-sm"
                aria-label="Buscar proveedores"
              />
              <Button onClick={() => openSupplierDialog()}>
                <Plus className="mr-1.5 size-4" />
                Nuevo proveedor
              </Button>
            </div>
          </CardHeader>
          <CardContent>
            {loadingSuppliers ? (
              <p className="py-6 text-center text-sm text-muted-foreground">
                Cargando proveedores...
              </p>
            ) : allSuppliers.length === 0 ? (
              <p className="py-6 text-center text-sm text-muted-foreground">
                No hay proveedores registrados.
              </p>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Nombre</TableHead>
                    <TableHead>RIF / Documento</TableHead>
                    <TableHead>Contacto</TableHead>
                    <TableHead>Teléfono</TableHead>
                    <TableHead>Estado</TableHead>
                    <TableHead className="text-right">Acciones</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {allSuppliers.map((s) => (
                    <TableRow key={s.id}>
                      <TableCell className="font-medium">{s.name}</TableCell>
                      <TableCell className="text-xs">{s.documentId ?? "—"}</TableCell>
                      <TableCell className="text-xs">{s.contactName ?? "—"}</TableCell>
                      <TableCell className="text-xs">{s.phone ?? "—"}</TableCell>
                      <TableCell>
                        {s.active ? (
                          <Badge variant="outline" className="border-emerald-600 text-emerald-700">
                            Activo
                          </Badge>
                        ) : (
                          <Badge variant="destructive">Inactivo</Badge>
                        )}
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1.5">
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => openSupplierDialog(s)}
                          >
                            <Pencil className="mr-1 size-3.5" />
                            Editar
                          </Button>
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() =>
                              toggleSupplierStatusMutation.mutate({
                                id: s.id,
                                active: !s.active,
                              })
                            }
                          >
                            {s.active ? "Desactivar" : "Reactivar"}
                          </Button>
                        </div>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </CardContent>
        </Card>
      )}

      {/* Modal detalle de compra */}
      <Dialog
        open={detailPurchaseId !== null}
        onOpenChange={(open) => !open && setDetailPurchaseId(null)}
      >
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>Compra {purchaseDetail?.purchaseNumber ?? ""}</DialogTitle>
          </DialogHeader>
          {purchaseDetail && (
            <div className="space-y-3 text-sm">
              <div className="grid grid-cols-2 gap-2 rounded-md border p-3 text-xs">
                <div>
                  <p className="text-muted-foreground">Proveedor</p>
                  <p className="font-semibold">{purchaseDetail.supplierName}</p>
                </div>
                <div className="text-right">
                  <p className="text-muted-foreground">Estado</p>
                  <div>{purchaseStatusBadge(purchaseDetail.purchaseStatus)}</div>
                </div>
                <div>
                  <p className="text-muted-foreground">Total ({purchaseDetail.currency})</p>
                  <p className="font-semibold tabular-nums">
                    {fmtAmount(purchaseDetail.currency, purchaseDetail.totalOriginalAmount)}
                  </p>
                </div>
                <div className="text-right">
                  <p className="text-muted-foreground">Equivalente USD</p>
                  <p className="font-medium tabular-nums">
                    {fmtUsd(purchaseDetail.totalAmountUsd)}
                  </p>
                </div>
              </div>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Producto</TableHead>
                    <TableHead className="text-right">Cant.</TableHead>
                    <TableHead className="text-right">Costo unit.</TableHead>
                    <TableHead className="text-right">Subtotal</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {purchaseDetail.items.map((item) => (
                    <TableRow key={item.id}>
                      <TableCell className="text-xs">
                        {item.productName} ({item.unitAbbreviation})
                      </TableCell>
                      <TableCell className="text-right text-xs tabular-nums">
                        {item.quantityEntered}
                      </TableCell>
                      <TableCell className="text-right text-xs tabular-nums">
                        {fmtAmount(purchaseDetail.currency, item.unitCost)}
                      </TableCell>
                      <TableCell className="text-right text-xs font-medium tabular-nums">
                        {fmtAmount(purchaseDetail.currency, item.lineTotal)}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          )}
          <DialogFooter>
            <Button variant="outline" onClick={() => setDetailPurchaseId(null)}>
              Cerrar
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Modal anular compra */}
      <Dialog
        open={cancelTargetId !== null}
        onOpenChange={(open) => !open && setCancelTargetId(null)}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Anular compra</DialogTitle>
          </DialogHeader>
          <div className="space-y-2 text-sm">
            <label className="text-xs font-medium text-muted-foreground" htmlFor="cmp-cancel-reason">
              Motivo de anulación *
            </label>
            <Input
              id="cmp-cancel-reason"
              placeholder="Ej. Error en factura del proveedor"
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
            />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setCancelTargetId(null)}>
              Cancelar
            </Button>
            <Button
              variant="destructive"
              disabled={!cancelReason.trim() || cancelMutation.isPending}
              onClick={() =>
                cancelTargetId !== null &&
                cancelMutation.mutate({ id: cancelTargetId, reason: cancelReason.trim() })
              }
            >
              Confirmar anulación
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Modal detalle y abono CxP */}
      <Dialog
        open={selectedApId !== null}
        onOpenChange={(open) => !open && setSelectedApId(null)}
      >
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>
              Cuenta por pagar {selectedApDetail?.purchaseNumber ?? ""}
            </DialogTitle>
          </DialogHeader>
          {loadingApDetail || !selectedApDetail ? (
            <p className="py-6 text-center text-sm text-muted-foreground">Cargando detalle...</p>
          ) : (
            <div className="space-y-4 text-sm">
              <div className="grid grid-cols-2 gap-3 rounded-md border p-3 text-xs">
                <div>
                  <p className="text-muted-foreground">Proveedor</p>
                  <p className="font-semibold">{selectedApDetail.supplierName}</p>
                </div>
                <div className="text-right">
                  <p className="text-muted-foreground">Estado</p>
                  <div className="mt-0.5">
                    {apStatusBadge(
                      selectedApDetail.status,
                      selectedApDetail.overdue,
                      selectedApDetail.dueSoon,
                    )}
                  </div>
                </div>
                <div>
                  <p className="text-muted-foreground">
                    Monto original ({selectedApDetail.currency})
                  </p>
                  <p className="font-medium tabular-nums">
                    {fmtAmount(selectedApDetail.currency, selectedApDetail.originalAmount)}
                  </p>
                </div>
                <div className="text-right">
                  <p className="text-muted-foreground">
                    Saldo pendiente ({selectedApDetail.currency})
                  </p>
                  <p className="text-base font-bold tabular-nums text-primary">
                    {fmtAmount(selectedApDetail.currency, selectedApDetail.outstandingAmount)}
                  </p>
                </div>
              </div>

              {(selectedApDetail.status === "UNPAID" ||
                selectedApDetail.status === "PARTIALLY_PAID") && (
                <div className="space-y-3 rounded-md border bg-muted/30 p-3">
                  <p className="text-xs font-semibold uppercase text-muted-foreground">
                    Registrar pago en {selectedApDetail.currency} (moneda única)
                  </p>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <select
                      aria-label="Método de pago CxP"
                      className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                      value={effectiveApMethod?.id ?? ""}
                      onChange={(e) => setPayMethodId(Number(e.target.value))}
                    >
                      {apCompatibleMethods.map((m) => (
                        <option key={m.id} value={m.id}>
                          {m.name} ({m.currency})
                        </option>
                      ))}
                    </select>
                    <Input
                      placeholder="Referencia (opcional)"
                      value={payRef}
                      onChange={(e) => setPayRef(e.target.value)}
                      maxLength={120}
                      aria-label="Referencia pago CxP"
                    />
                  </div>
                  <div className="flex gap-2">
                    <Input
                      type="number"
                      step="0.01"
                      placeholder={`Monto en ${selectedApDetail.currency}`}
                      value={payAmount}
                      onChange={(e) => setPayAmount(e.target.value)}
                      aria-label="Monto pago CxP"
                    />
                    <Button
                      type="button"
                      variant="outline"
                      onClick={() => setPayAmount(String(selectedApDetail.outstandingAmount))}
                    >
                      Liquidar todo
                    </Button>
                    <Button
                      type="button"
                      disabled={registerApPaymentMutation.isPending || !effectiveApMethod}
                      onClick={handleSubmitApPayment}
                    >
                      {registerApPaymentMutation.isPending ? "Guardando..." : "Registrar pago"}
                    </Button>
                  </div>
                </div>
              )}

              <div>
                <p className="mb-1.5 text-xs font-semibold uppercase text-muted-foreground">
                  Historial de pagos ({selectedApDetail.payments.length})
                </p>
                {selectedApDetail.payments.length === 0 ? (
                  <p className="text-xs text-muted-foreground">Sin pagos registrados aún.</p>
                ) : (
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Fecha</TableHead>
                        <TableHead>Método</TableHead>
                        <TableHead>Ref.</TableHead>
                        <TableHead className="text-right">Monto</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {selectedApDetail.payments.map((p) => (
                        <TableRow key={p.id}>
                          <TableCell className="text-xs">{fmtDate(p.paidAt)}</TableCell>
                          <TableCell className="text-xs">{p.paymentMethodName}</TableCell>
                          <TableCell className="text-xs">{p.reference ?? "—"}</TableCell>
                          <TableCell className="text-right font-medium tabular-nums">
                            {fmtAmount(p.currency, p.amount)}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                )}
              </div>
            </div>
          )}
          <DialogFooter>
            <Button variant="outline" onClick={() => setSelectedApId(null)}>
              Cerrar
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Modal crear / editar proveedor */}
      <Dialog open={supDialogOpen} onOpenChange={setSupDialogOpen}>
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>{editingSup ? "Editar proveedor" : "Nuevo proveedor"}</DialogTitle>
          </DialogHeader>
          <div className="space-y-3 text-sm">
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-name">
                Nombre o razón social *
              </label>
              <Input
                id="sup-name"
                value={supName}
                onChange={(e) => setSupName(e.target.value)}
                placeholder="Ej. Distribuidora Ferretera C.A."
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-doc">
                  RIF / Cédula
                </label>
                <Input id="sup-doc" value={supDoc} onChange={(e) => setSupDoc(e.target.value)} />
              </div>
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-contact">
                  Contacto
                </label>
                <Input
                  id="sup-contact"
                  value={supContact}
                  onChange={(e) => setSupContact(e.target.value)}
                />
              </div>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-phone">
                  Teléfono
                </label>
                <Input
                  id="sup-phone"
                  value={supPhone}
                  onChange={(e) => setSupPhone(e.target.value)}
                />
              </div>
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-email">
                  Correo
                </label>
                <Input
                  id="sup-email"
                  type="email"
                  value={supEmail}
                  onChange={(e) => setSupEmail(e.target.value)}
                />
              </div>
            </div>
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-addr">
                Dirección
              </label>
              <Input
                id="sup-addr"
                value={supAddress}
                onChange={(e) => setSupAddress(e.target.value)}
              />
            </div>
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="sup-notes">
                Notas
              </label>
              <Input
                id="sup-notes"
                value={supNotes}
                onChange={(e) => setSupNotes(e.target.value)}
              />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setSupDialogOpen(false)}>
              Cancelar
            </Button>
            <Button
              disabled={!supName.trim() || saveSupplierMutation.isPending}
              onClick={() =>
                saveSupplierMutation.mutate({
                  ...(editingSup ? { id: editingSup.id } : {}),
                  name: supName.trim(),
                  documentId: supDoc.trim() || null,
                  contactName: supContact.trim() || null,
                  phone: supPhone.trim() || null,
                  email: supEmail.trim() || null,
                  address: supAddress.trim() || null,
                  notes: supNotes.trim() || null,
                })
              }
            >
              {saveSupplierMutation.isPending ? "Guardando..." : "Guardar"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
      <QuickCreateProductDialog
        open={quickProdOpen}
        initialName={quickProdInitialName}
        onOpenChange={setQuickProdOpen}
        onCreated={(created) => {
          setSelectedProduct(created);
          setProdSearch(`${created.code} — ${created.name}`);
          setSelectedUnitId("");
          const baseCost = created.referenceUnitCostBaseUsd ?? 0;
          const defaultCost =
            currency === "USD" ? baseCost : +(baseCost * rate).toFixed(2);
          setLineCost(defaultCost > 0 ? String(defaultCost) : "");
        }}
      />
    </>
  );
}

function QuickCreateProductDialog({
  open,
  initialName,
  onOpenChange,
  onCreated,
}: {
  open: boolean;
  initialName: string;
  onOpenChange: (open: boolean) => void;
  onCreated: (product: ProductDto) => void;
}) {
  const queryClient = useQueryClient();
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [categoryId, setCategoryId] = useState<number | "">("");
  const [baseUnitId, setBaseUnitId] = useState<number | "">("");
  const [costUsd, setCostUsd] = useState("");
  const [markupPct, setMarkupPct] = useState("40");
  const [salePriceUsd, setSalePriceUsd] = useState("");
  const [offerPriceUsd, setOfferPriceUsd] = useState("");
  const [minimumStock, setMinimumStock] = useState("0");

  const { data: categories = [] } = useQuery({
    queryKey: ["catalog-categories"],
    queryFn: fetchCategories,
    enabled: open,
  });

  const { data: units = [] } = useQuery({
    queryKey: ["catalog-units"],
    queryFn: fetchUnits,
    enabled: open,
  });

  useEffect(() => {
    if (!open) return;
    setCode("");
    setName(initialName.trim());
    setCostUsd("");
    setMarkupPct("40");
    setSalePriceUsd("");
    setOfferPriceUsd("");
    setMinimumStock("0");
  }, [open, initialName]);

  useEffect(() => {
    if (!open) return;
    if (categoryId === "" && categories.length > 0) {
      const def =
        categories.find((c) => c.name.toLowerCase() === "general") ?? categories[0];
      if (def) setCategoryId(def.id);
    }
  }, [open, categories, categoryId]);

  useEffect(() => {
    if (!open) return;
    if (baseUnitId === "" && units.length > 0) {
      const def =
        units.find((u) => u.abbreviation.toUpperCase() === "UND") ?? units[0];
      if (def) setBaseUnitId(def.id);
    }
  }, [open, units, baseUnitId]);

  const selectedBaseUnit = useMemo(
    () => units.find((u) => u.id === baseUnitId) ?? null,
    [units, baseUnitId],
  );
  const baseAllowsFraction = selectedBaseUnit?.allowsFraction ?? false;

  const createMutation = useMutation({
    mutationFn: (payload: ProductPayload) => createProduct(payload),
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ["products", "compras"] });
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
      toast.success(`Producto ${created.code} — ${created.name} registrado en catálogo`);
      onCreated(created);
      onOpenChange(false);
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo registrar el producto");
    },
  });

  const handleSubmit = () => {
    if (!name.trim()) {
      toast.error("El nombre del producto es obligatorio");
      return;
    }
    if (categoryId === "" || baseUnitId === "") {
      toast.error("Selecciona categoría y unidad base");
      return;
    }
    const minStockNum = minimumStock.trim() === "" ? 0 : Number(minimumStock);
    if (!Number.isFinite(minStockNum) || minStockNum < 0) {
      toast.error("El stock mínimo debe ser mayor o igual a 0");
      return;
    }
    if (!baseAllowsFraction && !Number.isInteger(minStockNum)) {
      toast.error(
        `El stock mínimo debe ser un número entero para la unidad ${selectedBaseUnit?.name ?? "seleccionada"}`,
      );
      return;
    }

    const costNum = costUsd.trim() === "" ? 0 : Number(costUsd);
    if (!Number.isFinite(costNum) || costNum < 0) {
      toast.error("El costo USD debe ser mayor o igual a 0");
      return;
    }
    const markupNum = markupPct.trim() === "" ? 40 : Number(markupPct);
    if (!Number.isFinite(markupNum) || markupNum < 0) {
      toast.error("El margen % debe ser mayor o igual a 0");
      return;
    }
    const saleNum = salePriceUsd.trim() === "" ? null : Number(salePriceUsd);
    if (saleNum !== null && (!Number.isFinite(saleNum) || saleNum < 0)) {
      toast.error("El precio de venta USD debe ser mayor o igual a 0");
      return;
    }
    const offerNum = offerPriceUsd.trim() === "" ? null : Number(offerPriceUsd);
    if (offerNum !== null && (!Number.isFinite(offerNum) || offerNum <= 0)) {
      toast.error("El precio oferta USD debe ser mayor que 0");
      return;
    }

    createMutation.mutate({
      code: code.trim() || null,
      name: name.trim(),
      categoryId: Number(categoryId),
      baseUnitId: Number(baseUnitId),
      referenceUnitCostBaseUsd: costNum,
      markupPct: markupNum,
      salePrice: saleNum,
      offerPriceUsd: offerNum,
      minimumStock: minStockNum,
    });
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>Registrar producto nuevo en catálogo</DialogTitle>
        </DialogHeader>
        <div className="space-y-3 text-sm">
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-code"
              >
                Código (opcional)
              </label>
              <Input
                id="qp-code"
                placeholder="Vacío para autogenerar INT-XXXX"
                value={code}
                onChange={(e) => setCode(e.target.value)}
              />
            </div>
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-name"
              >
                Nombre *
              </label>
              <Input
                id="qp-name"
                placeholder="Ej. Brocha 3 pulgadas"
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-category"
              >
                Categoría *
              </label>
              <select
                id="qp-category"
                className="h-9 w-full rounded-md border border-input bg-card px-3 text-sm"
                value={categoryId}
                onChange={(e) => setCategoryId(e.target.value ? Number(e.target.value) : "")}
              >
                <option value="">Seleccione...</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-unit"
              >
                Unidad base *
              </label>
              <select
                id="qp-unit"
                className="h-9 w-full rounded-md border border-input bg-card px-3 text-sm"
                value={baseUnitId}
                onChange={(e) => setBaseUnitId(e.target.value ? Number(e.target.value) : "")}
              >
                <option value="">Seleccione...</option>
                {units.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.name} ({u.abbreviation}) —{" "}
                    {u.allowsFraction ? "Permite decimales" : "Solo enteros"}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-cost"
              >
                Costo USD (opc.)
              </label>
              <Input
                id="qp-cost"
                type="number"
                step="0.0001"
                min="0"
                placeholder="0.00"
                value={costUsd}
                onChange={(e) => setCostUsd(e.target.value)}
              />
            </div>
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-markup"
              >
                Margen %
              </label>
              <Input
                id="qp-markup"
                type="number"
                step="0.01"
                min="0"
                value={markupPct}
                onChange={(e) => setMarkupPct(e.target.value)}
              />
            </div>
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-sale"
              >
                Precio venta USD
              </label>
              <Input
                id="qp-sale"
                type="number"
                step="0.01"
                min="0"
                placeholder="Auto"
                value={salePriceUsd}
                onChange={(e) => setSalePriceUsd(e.target.value)}
              />
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-offer"
              >
                Oferta USD (opcional)
              </label>
              <Input
                id="qp-offer"
                type="number"
                step="0.01"
                min="0.01"
                placeholder="Sin oferta"
                value={offerPriceUsd}
                onChange={(e) => setOfferPriceUsd(e.target.value)}
              />
            </div>
            <div>
              <label
                className="mb-1 block text-xs font-medium text-muted-foreground"
                htmlFor="qp-min-stock"
              >
                Stock mínimo ({baseAllowsFraction ? "decimales" : "solo enteros"})
              </label>
              <Input
                id="qp-min-stock"
                type="number"
                step={baseAllowsFraction ? "0.01" : "1"}
                min="0"
                value={minimumStock}
                onChange={(e) => setMinimumStock(e.target.value)}
              />
            </div>
          </div>
        </div>
        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
            Cancelar
          </Button>
          <Button
            type="button"
            disabled={createMutation.isPending}
            onClick={handleSubmit}
          >
            {createMutation.isPending ? "Guardando..." : "Guardar y seleccionar"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
