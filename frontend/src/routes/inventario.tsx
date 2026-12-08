import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { createFileRoute } from "@tanstack/react-router";
import { AlertTriangle, ArrowDownCircle, ArrowUpCircle, ClipboardCheck } from "lucide-react";
import { useMemo, useState } from "react";
import { toast } from "sonner";

import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { StockBadge } from "@/components/app/StockBadge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import {
  createInventoryMovement,
  fetchInventoryMovements,
  fetchLowStockAlerts,
  fetchProducts,
  type InventoryMovementType,
  type InventoryReferenceType,
} from "@/services/api";

export const Route = createFileRoute("/inventario")({
  head: () => meta("Inventario y kardex", "Movimientos manuales de stock, alertas de stock bajo y kardex."),
  component: () => (
    <AdminOnly>
      <Inventario />
    </AdminOnly>
  ),
});

const REASONS = ["Conteo físico", "Ingreso inicial", "Merma", "Daño", "Corrección"];
const SELECT_CLASS = "h-9 w-full rounded-md border border-input bg-card px-3 text-sm";

const MOVEMENT_TYPE_LABELS: Record<InventoryMovementType, string> = {
  ENTRY: "Entrada",
  EXIT: "Salida",
  ADJUSTMENT: "Ajuste",
};

const MOVEMENT_FILTER_LABELS: Record<InventoryMovementType, string> = {
  ENTRY: "Entradas",
  EXIT: "Salidas",
  ADJUSTMENT: "Ajustes",
};

const REFERENCE_TYPE_LABELS: Record<InventoryReferenceType, string> = {
  MANUAL: "Manual",
  PURCHASE: "Compra",
  SALE: "Venta",
  EXCEL_IMPORT: "Importación Excel",
  CANCELLATION: "Anulación",
};

function fmtQty(value: number): string {
  if (!Number.isFinite(value)) return "0";
  return Number(value.toFixed(4)).toLocaleString("en-US", {
    maximumFractionDigits: 4,
  });
}

function fmtDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString("es-VE", {
    dateStyle: "short",
    timeStyle: "short",
  });
}

function hasFractionalPart(raw: string): boolean {
  const trimmed = raw.trim();
  if (!trimmed) return false;
  const num = Number(trimmed);
  if (!Number.isFinite(num)) return false;
  return !Number.isInteger(num);
}

function Inventario() {
  const queryClient = useQueryClient();

  const [selectedProductId, setSelectedProductId] = useState<string>("");
  const [mode, setMode] = useState<InventoryMovementType>("ENTRY");
  const [selectedProductUnitId, setSelectedProductUnitId] = useState<string>("");
  const [qtyInput, setQtyInput] = useState("");
  const [reason, setReason] = useState("");
  const [note, setNote] = useState("");

  const [kardexQuery, setKardexQuery] = useState("");
  const [typeFilter, setTypeFilter] = useState<InventoryMovementType | "ALL">("ALL");
  const [referenceFilter, setReferenceFilter] = useState<InventoryReferenceType | "ALL">("ALL");

  const productsQuery = useQuery({
    queryKey: ["catalog-products", { inventorySelector: true }],
    queryFn: () => fetchProducts({ includeInactive: false }),
  });

  const lowStockQuery = useQuery({
    queryKey: ["inventory-low-stock"],
    queryFn: fetchLowStockAlerts,
  });

  const movementsQuery = useQuery({
    queryKey: [
      "inventory-movements",
      {
        q: kardexQuery.trim(),
        movementType: typeFilter === "ALL" ? null : typeFilter,
        referenceType: referenceFilter === "ALL" ? null : referenceFilter,
      },
    ],
    queryFn: () =>
      fetchInventoryMovements({
        q: kardexQuery.trim(),
        movementType: typeFilter === "ALL" ? null : typeFilter,
        referenceType: referenceFilter === "ALL" ? null : referenceFilter,
      }),
  });

  const products = productsQuery.data ?? [];
  const lowStockAlerts = lowStockQuery.data ?? [];
  const movements = movementsQuery.data ?? [];

  const selectedProduct = useMemo(
    () => products.find((p) => String(p.id) === selectedProductId) ?? null,
    [products, selectedProductId],
  );

  const selectedUnit = useMemo(() => {
    if (!selectedProduct || mode === "ADJUSTMENT" || !selectedProductUnitId) return null;
    return selectedProduct.units.find((u) => String(u.id) === selectedProductUnitId) ?? null;
  }, [selectedProduct, mode, selectedProductUnitId]);

  const allowsFraction = selectedUnit
    ? selectedUnit.allowsFraction
    : (selectedProduct?.baseUnitAllowsFraction ?? true);

  const conversionFactor = selectedUnit ? selectedUnit.conversionFactorToBase : 1;

  const parsedQty = Number(qtyInput);
  const hasValidNumber = qtyInput.trim() !== "" && Number.isFinite(parsedQty);
  const baseQty = hasValidNumber ? Number((parsedQty * conversionFactor).toFixed(4)) : 0;

  const deltaBase = useMemo(() => {
    if (!selectedProduct || !hasValidNumber) return 0;
    if (mode === "ENTRY") return baseQty;
    if (mode === "EXIT") return -baseQty;
    return Number((parsedQty - selectedProduct.currentStock).toFixed(4));
  }, [selectedProduct, hasValidNumber, mode, baseQty, parsedQty]);

  const resultingStock = selectedProduct
    ? Number((selectedProduct.currentStock + deltaBase).toFixed(4))
    : 0;

  const validationError = useMemo(() => {
    if (!selectedProduct || !qtyInput.trim()) return null;
    if (!hasValidNumber) return "Ingresa una cantidad numérica válida.";
    if (mode === "ADJUSTMENT" && parsedQty < 0) {
      return "El conteo físico no puede ser negativo.";
    }
    if (mode !== "ADJUSTMENT" && parsedQty <= 0) {
      return "La cantidad debe ser mayor que cero.";
    }
    if (!allowsFraction && hasFractionalPart(qtyInput)) {
      const unitLabel = selectedUnit ? selectedUnit.unitName : selectedProduct.baseUnitName;
      return `La unidad "${unitLabel}" no admite cantidades fraccionadas.`;
    }
    if (selectedUnit && !selectedProduct.baseUnitAllowsFraction && !Number.isInteger(baseQty)) {
      return `La cantidad convertida (${fmtQty(baseQty)} ${selectedProduct.baseUnitAbbreviation}) debe ser entera para la unidad base.`;
    }
    if (resultingStock < 0) {
      return "El stock resultante no puede quedar negativo.";
    }
    if (mode === "ADJUSTMENT" && deltaBase === 0) {
      return "El conteo físico coincide con la existencia actual.";
    }
    return null;
  }, [
    selectedProduct,
    qtyInput,
    hasValidNumber,
    mode,
    parsedQty,
    allowsFraction,
    selectedUnit,
    baseQty,
    resultingStock,
    deltaBase,
  ]);

  const movementMutation = useMutation({
    mutationFn: createInventoryMovement,
    onSuccess: (created) => {
      const sign = created.quantityBaseSigned > 0 ? "+" : "";
      toast.success(
        `${created.productCode}: ${fmtQty(created.quantityBefore)} → ${fmtQty(created.quantityAfter)} ${created.baseUnitAbbreviation} (${sign}${fmtQty(created.quantityBaseSigned)})`,
      );
      setQtyInput("");
      setReason("");
      setNote("");
      void queryClient.invalidateQueries({ queryKey: ["inventory-movements"] });
      void queryClient.invalidateQueries({ queryKey: ["inventory-low-stock"] });
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo registrar el movimiento de inventario");
    },
  });

  const handleModeChange = (nextMode: InventoryMovementType) => {
    setMode(nextMode);
    if (nextMode === "ADJUSTMENT") {
      setSelectedProductUnitId("");
    }
  };

  const handleProductChange = (productId: string) => {
    setSelectedProductId(productId);
    setSelectedProductUnitId("");
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedProduct) {
      toast.error("Selecciona un producto");
      return;
    }
    if (!qtyInput.trim() || !hasValidNumber) {
      toast.error("Ingresa una cantidad válida");
      return;
    }
    if (validationError) {
      toast.error(validationError);
      return;
    }
    if (!reason.trim()) {
      toast.error("El motivo es obligatorio");
      return;
    }

    movementMutation.mutate({
      productId: selectedProduct.id,
      movementType: mode,
      productUnitId: mode === "ADJUSTMENT" || !selectedProductUnitId ? null : Number(selectedProductUnitId),
      quantity: parsedQty,
      reason: reason.trim(),
      note: note.trim() || null,
    });
  };

  const outOfStockCount = lowStockAlerts.filter((a) => a.outOfStock).length;
  const lowOnlyCount = lowStockAlerts.length - outOfStockCount;

  return (
    <>
      <PageHeader
        title="Control de inventario"
        subtitle="Movimientos manuales, alertas de stock bajo y kardex"
      />

      <Card className="mb-6">
        <CardHeader className="pb-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <CardTitle className="flex items-center gap-2 text-base">
              <AlertTriangle className="size-4 text-amber-600" />
              Alertas de stock bajo y agotados
            </CardTitle>
            <div className="flex items-center gap-2 text-xs">
              <Badge className="bg-red-500/15 text-red-700 border-red-500/30 dark:text-red-300">
                {outOfStockCount} agotado{outOfStockCount === 1 ? "" : "s"}
              </Badge>
              <Badge className="bg-amber-500/15 text-amber-700 border-amber-500/30 dark:text-amber-300">
                {lowOnlyCount} stock bajo
              </Badge>
            </div>
          </div>
        </CardHeader>
        <CardContent>
          {lowStockQuery.isLoading ? (
            <p className="text-sm text-muted-foreground">Cargando alertas…</p>
          ) : lowStockAlerts.length === 0 ? (
            <p className="text-sm text-muted-foreground">
              Todos los productos activos superan su stock mínimo.
            </p>
          ) : (
            <div className="flex flex-wrap gap-2">
              {lowStockAlerts.map((alert) => (
                <button
                  key={alert.productId}
                  type="button"
                  onClick={() => handleProductChange(String(alert.productId))}
                  className={`inline-flex items-center gap-2 rounded-md border px-2.5 py-1.5 text-left text-xs transition hover:opacity-90 ${
                    alert.outOfStock
                      ? "border-red-500/40 bg-red-500/10 text-red-700 dark:text-red-300"
                      : "border-amber-500/40 bg-amber-500/10 text-amber-800 dark:text-amber-300"
                  }`}
                >
                  <span className="font-mono font-semibold">{alert.productCode}</span>
                  <span className="max-w-44 truncate">{alert.productName}</span>
                  <span className="tabular-nums font-semibold">
                    {fmtQty(alert.currentStock)} / mín {fmtQty(alert.minimumStock)} {alert.baseUnitAbbreviation}
                  </span>
                </button>
              ))}
            </div>
          )}
        </CardContent>
      </Card>

      <div className="grid gap-6 xl:grid-cols-[390px_minmax(0,1fr)]">
        <Card className="h-fit">
          <CardHeader>
            <CardTitle className="text-base">Registrar movimiento manual</CardTitle>
          </CardHeader>
          <CardContent>
            <form className="space-y-3 text-sm" onSubmit={handleSubmit}>
              <label className="block space-y-1">
                <span className="text-xs font-medium text-muted-foreground">Producto</span>
                <select
                  aria-label="Producto"
                  className={SELECT_CLASS}
                  value={selectedProductId}
                  onChange={(e) => handleProductChange(e.target.value)}
                >
                  <option value="">Seleccionar producto…</option>
                  {products.map((p) => (
                    <option key={p.id} value={String(p.id)}>
                      {p.code} — {p.name} ({fmtQty(p.currentStock)} {p.baseUnitAbbreviation})
                    </option>
                  ))}
                </select>
              </label>

              {selectedProduct && (
                <div className="flex items-center justify-between rounded-md bg-secondary px-3 py-2">
                  <span className="text-xs text-muted-foreground">Existencia actual:</span>
                  <StockBadge
                    currentStock={selectedProduct.currentStock}
                    minimumStock={selectedProduct.minimumStock}
                    unitAbbreviation={selectedProduct.baseUnitAbbreviation}
                  />
                </div>
              )}

              <div className="grid grid-cols-3 gap-1.5">
                <Button
                  type="button"
                  size="sm"
                  variant={mode === "ENTRY" ? "default" : "outline"}
                  onClick={() => handleModeChange("ENTRY")}
                >
                  <ArrowUpCircle className="size-3.5" />
                  Entrada
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant={mode === "EXIT" ? "default" : "outline"}
                  onClick={() => handleModeChange("EXIT")}
                >
                  <ArrowDownCircle className="size-3.5" />
                  Salida
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant={mode === "ADJUSTMENT" ? "default" : "outline"}
                  onClick={() => handleModeChange("ADJUSTMENT")}
                >
                  <ClipboardCheck className="size-3.5" />
                  Fijar conteo
                </Button>
              </div>

              {selectedProduct && mode !== "ADJUSTMENT" && (
                <label className="block space-y-1">
                  <span className="text-xs font-medium text-muted-foreground">Unidad</span>
                  <select
                    aria-label="Unidad"
                    className={SELECT_CLASS}
                    value={selectedProductUnitId}
                    onChange={(e) => setSelectedProductUnitId(e.target.value)}
                  >
                    <option value="">
                      {selectedProduct.baseUnitName} ({selectedProduct.baseUnitAbbreviation}) — Base
                    </option>
                    {selectedProduct.units.map((u) => (
                      <option key={u.id} value={String(u.id)}>
                        {u.unitName} ({u.unitAbbreviation}) — ×{fmtQty(u.conversionFactorToBase)}{" "}
                        {selectedProduct.baseUnitAbbreviation}
                      </option>
                    ))}
                  </select>
                </label>
              )}

              <label className="block space-y-1">
                <span className="text-xs font-medium text-muted-foreground">
                  {mode === "ADJUSTMENT"
                    ? `Cantidad contada (${selectedProduct?.baseUnitAbbreviation ?? "unidad base"})`
                    : "Cantidad"}
                </span>
                <Input
                  type="number"
                  min={mode === "ADJUSTMENT" ? "0" : allowsFraction ? "0.0001" : "1"}
                  step={allowsFraction ? "0.0001" : "1"}
                  value={qtyInput}
                  onChange={(e) => setQtyInput(e.target.value)}
                  placeholder={allowsFraction ? "Ej. 12.5" : "Ej. 10"}
                />
              </label>

              <label className="block space-y-1">
                <span className="text-xs font-medium text-muted-foreground">Motivo (obligatorio)</span>
                <select
                  aria-label="Motivo"
                  className={SELECT_CLASS}
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                >
                  <option value="">Seleccionar motivo…</option>
                  {REASONS.map((r) => (
                    <option key={r} value={r}>
                      {r}
                    </option>
                  ))}
                </select>
              </label>

              <label className="block space-y-1">
                <span className="text-xs font-medium text-muted-foreground">Observación</span>
                <Input
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Detalle opcional"
                />
              </label>

              {selectedProduct && qtyInput.trim() && hasValidNumber && (
                <div className="rounded-md border bg-muted/40 px-3 py-2 text-xs">
                  <p className="text-muted-foreground">
                    Resultado:{" "}
                    <b className="tabular-nums text-foreground">
                      {fmtQty(selectedProduct.currentStock)} → {fmtQty(resultingStock)}{" "}
                      {selectedProduct.baseUnitAbbreviation}
                    </b>{" "}
                    <span className={deltaBase >= 0 ? "text-emerald-600" : "text-red-600"}>
                      ({deltaBase >= 0 ? "+" : ""}
                      {fmtQty(deltaBase)})
                    </span>
                  </p>
                </div>
              )}

              {validationError && (
                <p role="alert" className="rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs font-medium text-red-700 dark:text-red-300">
                  {validationError}
                </p>
              )}

              <Button
                type="submit"
                className="w-full"
                disabled={movementMutation.isPending || Boolean(validationError)}
              >
                {movementMutation.isPending ? "Registrando…" : "Registrar movimiento"}
              </Button>
            </form>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="text-base">Kardex de movimientos</CardTitle>
            <div className="flex flex-wrap items-center gap-2 pt-2">
              <Input
                className="w-56"
                placeholder="Filtrar por código o nombre…"
                value={kardexQuery}
                onChange={(e) => setKardexQuery(e.target.value)}
                aria-label="Filtrar kardex por producto"
              />
              {(["ALL", "ENTRY", "EXIT", "ADJUSTMENT"] as const).map((t) => (
                <Button
                  key={t}
                  type="button"
                  size="sm"
                  variant={typeFilter === t ? "default" : "outline"}
                  onClick={() => setTypeFilter(t)}
                >
                  {t === "ALL" ? "Todos" : MOVEMENT_FILTER_LABELS[t]}
                </Button>
              ))}
              <select
                aria-label="Filtrar por origen"
                className="h-8 rounded-md border border-input bg-card px-2.5 text-xs"
                value={referenceFilter}
                onChange={(e) => setReferenceFilter(e.target.value as InventoryReferenceType | "ALL")}
              >
                <option value="ALL">Todos los orígenes</option>
                {(["MANUAL", "PURCHASE", "SALE", "EXCEL_IMPORT", "CANCELLATION"] as const).map((ref) => (
                  <option key={ref} value={ref}>
                    {REFERENCE_TYPE_LABELS[ref]}
                  </option>
                ))}
              </select>
            </div>
          </CardHeader>
          <CardContent>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Fecha</TableHead>
                  <TableHead>Producto</TableHead>
                  <TableHead>Tipo / Origen</TableHead>
                  <TableHead className="text-right">Anterior</TableHead>
                  <TableHead className="text-right">Variación</TableHead>
                  <TableHead className="text-right">Resultante</TableHead>
                  <TableHead>Usuario</TableHead>
                  <TableHead>Motivo</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {movementsQuery.isLoading && (
                  <TableRow>
                    <TableCell colSpan={8} className="py-8 text-center text-muted-foreground">
                      Cargando kardex…
                    </TableCell>
                  </TableRow>
                )}
                {!movementsQuery.isLoading &&
                  movements.map((m) => (
                    <TableRow key={m.id}>
                      <TableCell className="whitespace-nowrap text-xs text-muted-foreground">
                        {fmtDateTime(m.occurredAt)}
                      </TableCell>
                      <TableCell>
                        <span className="font-mono text-xs">{m.productCode}</span>
                        <div className="max-w-48 truncate text-xs text-muted-foreground">
                          {m.productName}
                        </div>
                      </TableCell>
                      <TableCell>
                        <div className="flex flex-wrap items-center gap-1">
                          <Badge variant="secondary">{MOVEMENT_TYPE_LABELS[m.movementType]}</Badge>
                          <Badge variant="outline" className="text-[11px]">
                            {REFERENCE_TYPE_LABELS[m.referenceType]}
                          </Badge>
                        </div>
                      </TableCell>
                      <TableCell className="text-right tabular-nums text-xs text-muted-foreground">
                        {fmtQty(m.quantityBefore)} {m.baseUnitAbbreviation}
                      </TableCell>
                      <TableCell
                        className={`text-right tabular-nums font-medium ${
                          m.quantityBaseSigned < 0
                            ? "text-red-600 dark:text-red-400"
                            : "text-emerald-600 dark:text-emerald-400"
                        }`}
                      >
                        {m.quantityBaseSigned > 0 ? "+" : ""}
                        {fmtQty(m.quantityBaseSigned)} {m.baseUnitAbbreviation}
                      </TableCell>
                      <TableCell className="text-right tabular-nums font-semibold">
                        {fmtQty(m.quantityAfter)} {m.baseUnitAbbreviation}
                      </TableCell>
                      <TableCell className="text-xs">{m.userFullName}</TableCell>
                      <TableCell className="max-w-52 truncate text-xs text-muted-foreground" title={m.reason}>
                        {m.reason}
                      </TableCell>
                    </TableRow>
                  ))}
                {!movementsQuery.isLoading && movements.length === 0 && (
                  <TableRow>
                    <TableCell colSpan={8} className="py-8 text-center text-muted-foreground">
                      Sin movimientos registrados
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </CardContent>
        </Card>
      </div>
    </>
  );
}
