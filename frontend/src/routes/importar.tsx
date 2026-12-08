import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { createFileRoute, Link } from "@tanstack/react-router";
import { CheckCircle2, Download, FileSpreadsheet, History, Upload } from "lucide-react";
import { useMemo, useState } from "react";
import { toast } from "sonner";

import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { fmtUsd } from "@/lib/store";
import {
  confirmExcelImport,
  downloadImportTemplate,
  fetchImportBatchDetail,
  fetchImportBatches,
  previewExcelImport,
  type ImportBatchDetailDto,
  type ImportItemStatus,
  type ImportPreviewResponse,
  type ImportPreviewRowStatus,
} from "@/services/api";

export const Route = createFileRoute("/importar")({
  head: () => meta("Importar Excel", "Carga masiva de productos, precios y stock inicial desde Excel o CSV."),
  component: () => (
    <AdminOnly>
      <Importar />
    </AdminOnly>
  ),
});

type PreviewFilter = "ALL" | ImportPreviewRowStatus;

const PREVIEW_STATUS_LABEL: Record<ImportPreviewRowStatus, string> = {
  READY: "Listo",
  READY_PRICE_PENDING: "Precio pendiente",
  SKIPPED_DUPLICATE: "Duplicado omitido",
  ERROR: "Error",
};

const PREVIEW_STATUS_BADGE: Record<ImportPreviewRowStatus, string> = {
  READY: "bg-emerald-500/15 text-emerald-700 border-emerald-500/30 dark:text-emerald-300",
  READY_PRICE_PENDING: "bg-amber-500/15 text-amber-700 border-amber-500/30 dark:text-amber-300",
  SKIPPED_DUPLICATE: "bg-zinc-500/15 text-zinc-700 border-zinc-500/30 dark:text-zinc-300",
  ERROR: "bg-red-500/15 text-red-700 border-red-500/30 dark:text-red-300",
};

const ITEM_STATUS_LABEL: Record<ImportItemStatus, string> = {
  IMPORTED: "Importado",
  SKIPPED_DUPLICATE: "Duplicado omitido",
  ERROR: "Error",
};

function fmtQty(value: number): string {
  if (!Number.isFinite(value)) return "0";
  return Number(value.toFixed(4)).toLocaleString("en-US", { maximumFractionDigits: 4 });
}

function fmtDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString("es-VE", { dateStyle: "short", timeStyle: "short" });
}

function Importar() {
  const queryClient = useQueryClient();

  const [step, setStep] = useState<1 | 2 | 3>(1);
  const [drag, setDrag] = useState(false);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<ImportPreviewResponse | null>(null);
  const [statusFilter, setStatusFilter] = useState<PreviewFilter>("ALL");
  const [confirmedBatch, setConfirmedBatch] = useState<ImportBatchDetailDto | null>(null);
  const [detailBatchId, setDetailBatchId] = useState<number | null>(null);

  const batchesQuery = useQuery({
    queryKey: ["import-batches"],
    queryFn: fetchImportBatches,
  });

  const batchDetailQuery = useQuery({
    queryKey: ["import-batch-detail", detailBatchId],
    queryFn: () => fetchImportBatchDetail(detailBatchId!),
    enabled: detailBatchId !== null,
  });

  const previewMutation = useMutation({
    mutationFn: ({ file, sheetName }: { file: File; sheetName?: string | null }) =>
      previewExcelImport(file, sheetName),
    onSuccess: (data) => {
      setPreview(data);
      setStatusFilter("ALL");
      setStep(2);
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo analizar el archivo");
    },
  });

  const confirmMutation = useMutation({
    mutationFn: ({ file, sheetName }: { file: File; sheetName?: string | null }) =>
      confirmExcelImport(file, sheetName),
    onSuccess: (batch) => {
      setConfirmedBatch(batch);
      setStep(3);
      toast.success(`Lote #${batch.id}: ${batch.importedCount} productos importados`);
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
      void queryClient.invalidateQueries({ queryKey: ["catalog-categories"] });
      void queryClient.invalidateQueries({ queryKey: ["inventory-movements"] });
      void queryClient.invalidateQueries({ queryKey: ["inventory-low-stock"] });
      void queryClient.invalidateQueries({ queryKey: ["import-batches"] });
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo confirmar la importación");
    },
  });

  const handleFile = (file: File) => {
    setSelectedFile(file);
    previewMutation.mutate({ file });
  };

  const handleTemplateDownload = async (format: "xlsx" | "csv") => {
    try {
      await downloadImportTemplate(format);
      toast.success(`Plantilla .${format} descargada`);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "No se pudo descargar la plantilla");
    }
  };

  const filteredRows = useMemo(() => {
    if (!preview) return [];
    if (statusFilter === "ALL") return preview.rows;
    return preview.rows.filter((r) => r.status === statusFilter);
  }, [preview, statusFilter]);

  const validCount = preview ? preview.readyCount + preview.pricePendingCount : 0;
  const batches = batchesQuery.data ?? [];

  return (
    <>
      <PageHeader
        title="Importación masiva"
        subtitle="Carga productos nuevos desde plantilla oficial o pestaña 'ventas' (.xlsx / .csv) con trazabilidad completa"
      >
        <div className="flex flex-wrap items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => void handleTemplateDownload("xlsx")}
          >
            <Download className="size-3.5" />
            Plantilla .xlsx
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => void handleTemplateDownload("csv")}
          >
            <Download className="size-3.5" />
            Plantilla .csv
          </Button>
        </div>
      </PageHeader>

      <ol className="mb-6 flex flex-wrap gap-2 text-sm">
        {["Subir archivo", "Vista previa y validación", "Confirmar"].map((label, idx) => {
          const stepNumber = idx + 1;
          const active = step === stepNumber;
          const done = step > stepNumber;
          return (
            <li
              key={label}
              className={`flex items-center gap-2 rounded-full border px-3 py-1 ${
                active
                  ? "border-primary bg-primary text-primary-foreground"
                  : done
                    ? "border-primary text-primary"
                    : "text-muted-foreground"
              }`}
            >
              <span className="font-semibold">{stepNumber}</span>
              {label}
            </li>
          );
        })}
      </ol>

      {step === 1 && (
        <Card className="mb-8">
          <CardContent className="p-6">
            <label
              onDragOver={(e) => {
                e.preventDefault();
                setDrag(true);
              }}
              onDragLeave={() => setDrag(false)}
              onDrop={(e) => {
                e.preventDefault();
                setDrag(false);
                const file = e.dataTransfer.files[0];
                if (file) handleFile(file);
              }}
              className={`flex cursor-pointer flex-col items-center justify-center gap-3 rounded-lg border-2 border-dashed p-12 text-center transition-colors ${
                drag ? "border-primary bg-accent" : "border-border"
              }`}
            >
              <Upload className="size-10 text-muted-foreground" />
              <p className="font-medium">
                {previewMutation.isPending
                  ? "Analizando archivo…"
                  : "Arrastra tu archivo .xlsx o .csv aquí"}
              </p>
              <p className="text-sm text-muted-foreground">
                o haz clic para seleccionarlo desde tu equipo
              </p>
              <input
                type="file"
                accept=".xlsx,.csv"
                className="hidden"
                aria-label="Seleccionar archivo Excel o CSV"
                disabled={previewMutation.isPending}
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file) handleFile(file);
                  e.currentTarget.value = "";
                }}
              />
            </label>
            <div className="mt-4 rounded-md bg-muted/50 p-3 text-xs text-muted-foreground">
              <p className="font-medium text-foreground">Reglas de importación segura:</p>
              <ul className="mt-1 list-disc space-y-0.5 pl-4">
                <li>
                  Plantilla reducida del cliente (hoja <code>ventas</code>):{" "}
                  <code>codigo</code>, <code>Productos</code>, <code>compra</code>,{" "}
                  <code>oferta $</code>, <code>venta bcv</code> (también soporta columnas
                  opcionales como <code>categoria</code>, <code>unidad_base</code>,{" "}
                  <code>margen_pct</code>, <code>stock_inicial</code> y{" "}
                  <code>stock_minimo</code>).
                </li>
                <li>
                  Si <code>oferta $</code> es mayor o igual que <code>venta bcv</code> (o el
                  precio regular está pendiente), el producto se importa igual omitiendo la oferta
                  con un aviso.
                </li>
                <li>
                  Solo crea productos nuevos: los códigos existentes (o productos sin código con
                  el mismo nombre exacto) se omiten automáticamente sin sobrescribir.
                </li>
                <li>
                  Las filas sin código autogeneran <code>INT-XXXX</code> y las filas sin costo/precio
                  se marcan como <strong>Precio pendiente</strong>.
                </li>
              </ul>
            </div>
          </CardContent>
        </Card>
      )}

      {step === 2 && preview && (
        <div className="mb-8 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-2 text-sm">
              <FileSpreadsheet className="size-4 text-muted-foreground" />
              <span className="font-medium">{preview.fileName}</span>
              <Badge className={PREVIEW_STATUS_BADGE.READY}>{preview.readyCount} listos</Badge>
              <Badge className={PREVIEW_STATUS_BADGE.READY_PRICE_PENDING}>
                {preview.pricePendingCount} precio pendiente
              </Badge>
              <Badge className={PREVIEW_STATUS_BADGE.SKIPPED_DUPLICATE}>
                {preview.skippedDuplicateCount} duplicados omitidos
              </Badge>
              <Badge className={PREVIEW_STATUS_BADGE.ERROR}>{preview.errorCount} errores</Badge>
            </div>

            {preview.availableSheets.length > 1 && (
              <label className="flex items-center gap-2 text-xs">
                <span className="font-medium text-muted-foreground">Hoja del libro:</span>
                <select
                  aria-label="Hoja del libro"
                  className="h-8 rounded-md border border-input bg-card px-2.5 text-xs"
                  value={preview.selectedSheet}
                  disabled={previewMutation.isPending}
                  onChange={(e) => {
                    if (selectedFile) {
                      previewMutation.mutate({ file: selectedFile, sheetName: e.target.value });
                    }
                  }}
                >
                  {preview.availableSheets.map((sheet) => (
                    <option key={sheet} value={sheet}>
                      {sheet}
                    </option>
                  ))}
                </select>
              </label>
            )}
          </div>

          {preview.newCategories.length > 0 && (
            <div className="rounded-md border border-amber-500/30 bg-amber-500/10 px-3 py-2 text-xs text-amber-800 dark:text-amber-300">
              Se crearán {preview.newCategories.length} categoría(s) nueva(s) al confirmar:{" "}
              <strong>{preview.newCategories.join(", ")}</strong>
            </div>
          )}

          <div className="flex flex-wrap gap-1.5">
            {(
              [
                ["ALL", `Todos (${preview.totalRows})`],
                ["READY", `Listos (${preview.readyCount})`],
                ["READY_PRICE_PENDING", `Precio pendiente (${preview.pricePendingCount})`],
                ["SKIPPED_DUPLICATE", `Duplicados (${preview.skippedDuplicateCount})`],
                ["ERROR", `Errores (${preview.errorCount})`],
              ] as const
            ).map(([key, label]) => (
              <Button
                key={key}
                type="button"
                size="sm"
                variant={statusFilter === key ? "default" : "outline"}
                onClick={() => setStatusFilter(key)}
              >
                {label}
              </Button>
            ))}
          </div>

          <Card className="p-0">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Fila</TableHead>
                  <TableHead>Estado</TableHead>
                  <TableHead>Código</TableHead>
                  <TableHead>Nombre</TableHead>
                  <TableHead>Categoría</TableHead>
                  <TableHead>Unidad</TableHead>
                  <TableHead className="text-right">Costo USD</TableHead>
                  <TableHead className="text-right">Precio USD</TableHead>
                  <TableHead className="text-right">Oferta USD</TableHead>
                  <TableHead className="text-right">Stock inicial</TableHead>
                  <TableHead>Detalle</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {filteredRows.map((row) => (
                  <TableRow key={row.rowNumber}>
                    <TableCell className="tabular-nums text-xs text-muted-foreground">
                      {row.rowNumber}
                    </TableCell>
                    <TableCell>
                      <Badge className={PREVIEW_STATUS_BADGE[row.status]}>
                        {PREVIEW_STATUS_LABEL[row.status]}
                      </Badge>
                    </TableCell>
                    <TableCell className="font-mono text-xs">
                      {row.autoGeneratedCode ? (
                        <span className="text-muted-foreground">Autogenerar INT</span>
                      ) : (
                        row.resolvedCodePreview
                      )}
                    </TableCell>
                    <TableCell className="max-w-48 truncate font-medium" title={row.name}>
                      {row.name || "—"}
                    </TableCell>
                    <TableCell className="text-xs">
                      <span>{row.categoryName ?? "—"}</span>
                      {row.newCategory && (
                        <Badge variant="outline" className="ml-1 text-[10px]">
                          Nueva
                        </Badge>
                      )}
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {row.baseUnitAbbreviation ?? "—"}
                    </TableCell>
                    <TableCell className="text-right tabular-nums text-xs">
                      {row.costBaseUsd !== null ? fmtUsd(row.costBaseUsd) : "—"}
                    </TableCell>
                    <TableCell className="text-right tabular-nums text-xs font-medium">
                      {row.salePriceUsd !== null ? fmtUsd(row.salePriceUsd) : "—"}
                    </TableCell>
                    <TableCell className="text-right tabular-nums text-xs">
                      {row.offerPriceUsd !== null ? fmtUsd(row.offerPriceUsd) : "—"}
                    </TableCell>
                    <TableCell className="text-right tabular-nums text-xs">
                      {fmtQty(row.initialStock)}
                    </TableCell>
                    <TableCell className="max-w-56 text-xs text-muted-foreground">
                      {row.messages.length === 0
                        ? "—"
                        : row.messages.map((msg, i) => (
                            <span
                              key={i}
                              className={
                                msg.startsWith("Aviso:")
                                  ? "block font-medium text-amber-700 dark:text-amber-300"
                                  : "block"
                              }
                            >
                              {msg}
                            </span>
                          ))}
                    </TableCell>
                  </TableRow>
                ))}
                {filteredRows.length === 0 && (
                  <TableRow>
                    <TableCell colSpan={11} className="py-8 text-center text-muted-foreground">
                      No hay filas en esta categoría de filtro.
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </Card>

          {validCount === 0 && (
            <p
              role="alert"
              className="rounded-md border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs font-medium text-red-700 dark:text-red-300"
            >
              No hay filas válidas para importar en este archivo. Corrige los errores o verifica los
              duplicados antes de confirmar.
            </p>
          )}

          <div className="flex justify-end gap-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setStep(1);
                setPreview(null);
                setSelectedFile(null);
              }}
            >
              Cambiar archivo
            </Button>
            <Button
              type="button"
              disabled={validCount === 0 || confirmMutation.isPending || !selectedFile}
              onClick={() => {
                if (selectedFile) {
                  confirmMutation.mutate({
                    file: selectedFile,
                    sheetName: preview.selectedSheet,
                  });
                }
              }}
            >
              {confirmMutation.isPending
                ? "Importando…"
                : `Confirmar importación (${validCount} productos)`}
            </Button>
          </div>
        </div>
      )}

      {step === 3 && confirmedBatch && (
        <Card className="mb-8">
          <CardContent className="flex flex-col items-center gap-3 p-10 text-center">
            <CheckCircle2 className="size-12 text-emerald-600" />
            <h2 className="text-lg font-semibold">
              Importación completada — Lote #{confirmedBatch.id}
            </h2>
            <p className="text-sm text-muted-foreground">
              {confirmedBatch.importedCount} producto(s) creado(s) ({confirmedBatch.pricePendingCount}{" "}
              con precio pendiente), {confirmedBatch.skippedDuplicateCount} duplicado(s) omitido(s),{" "}
              {confirmedBatch.errorCount} fila(s) con error y {confirmedBatch.categoriesCreatedCount}{" "}
              categoría(s) nueva(s).
            </p>
            <div className="mt-2 flex flex-wrap justify-center gap-2">
              <Button asChild variant="outline">
                <Link to="/catalogo">Ver en catálogo</Link>
              </Button>
              <Button asChild variant="outline">
                <Link to="/inventario">Ver kardex</Link>
              </Button>
              <Button
                type="button"
                onClick={() => {
                  setPreview(null);
                  setConfirmedBatch(null);
                  setSelectedFile(null);
                  setStep(1);
                }}
              >
                Nueva importación
              </Button>
            </div>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-base">
            <History className="size-4 text-muted-foreground" />
            Historial de importaciones
          </CardTitle>
        </CardHeader>
        <CardContent>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Lote</TableHead>
                <TableHead>Fecha</TableHead>
                <TableHead>Archivo / Hoja</TableHead>
                <TableHead>Usuario</TableHead>
                <TableHead className="text-right">Importados</TableHead>
                <TableHead className="text-right">Duplicados</TableHead>
                <TableHead className="text-right">Errores</TableHead>
                <TableHead className="text-right">Detalle</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {batchesQuery.isLoading && (
                <TableRow>
                  <TableCell colSpan={8} className="py-6 text-center text-muted-foreground">
                    Cargando historial…
                  </TableCell>
                </TableRow>
              )}
              {!batchesQuery.isLoading &&
                batches.map((b) => (
                  <TableRow key={b.id}>
                    <TableCell className="font-mono text-xs">#{b.id}</TableCell>
                    <TableCell className="whitespace-nowrap text-xs text-muted-foreground">
                      {fmtDateTime(b.importedAt)}
                    </TableCell>
                    <TableCell className="text-xs">
                      <span className="font-medium">{b.fileName}</span>
                      {b.sheetName && (
                        <span className="ml-1 text-muted-foreground">({b.sheetName})</span>
                      )}
                    </TableCell>
                    <TableCell className="text-xs">{b.importedByFullName}</TableCell>
                    <TableCell className="text-right tabular-nums text-xs font-semibold text-emerald-700 dark:text-emerald-300">
                      {b.importedCount}
                    </TableCell>
                    <TableCell className="text-right tabular-nums text-xs text-muted-foreground">
                      {b.skippedDuplicateCount}
                    </TableCell>
                    <TableCell className="text-right tabular-nums text-xs text-red-600 dark:text-red-400">
                      {b.errorCount}
                    </TableCell>
                    <TableCell className="text-right">
                      <Button
                        type="button"
                        size="sm"
                        variant="ghost"
                        onClick={() => setDetailBatchId(b.id)}
                      >
                        Ver detalle
                      </Button>
                    </TableCell>
                  </TableRow>
                ))}
              {!batchesQuery.isLoading && batches.length === 0 && (
                <TableRow>
                  <TableCell colSpan={8} className="py-6 text-center text-muted-foreground">
                    Aún no se han ejecutado importaciones masivas.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <Dialog open={detailBatchId !== null} onOpenChange={(open) => !open && setDetailBatchId(null)}>
        <DialogContent className="max-w-4xl">
          <DialogHeader>
            <DialogTitle>
              Detalle de lote #{detailBatchId}
              {batchDetailQuery.data ? ` — ${batchDetailQuery.data.fileName}` : ""}
            </DialogTitle>
          </DialogHeader>
          {batchDetailQuery.isLoading ? (
            <p className="py-6 text-center text-sm text-muted-foreground">Cargando filas del lote…</p>
          ) : batchDetailQuery.data ? (
            <div className="max-h-[60vh] overflow-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Fila</TableHead>
                    <TableHead>Estado</TableHead>
                    <TableHead>Código</TableHead>
                    <TableHead>Producto</TableHead>
                    <TableHead className="text-right">Stock inicial</TableHead>
                    <TableHead>Detalle</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {batchDetailQuery.data.items.map((item) => (
                    <TableRow key={item.id}>
                      <TableCell className="tabular-nums text-xs">{item.rowNumber}</TableCell>
                      <TableCell>
                        <Badge variant="outline">{ITEM_STATUS_LABEL[item.status]}</Badge>
                      </TableCell>
                      <TableCell className="font-mono text-xs">
                        {item.resolvedCode ?? item.rawCode ?? "—"}
                      </TableCell>
                      <TableCell className="text-xs font-medium">
                        {item.productName ?? "—"}
                      </TableCell>
                      <TableCell className="text-right tabular-nums text-xs">
                        {fmtQty(item.initialStock)} {item.baseUnitAbbreviation ?? ""}
                      </TableCell>
                      <TableCell className="text-xs text-muted-foreground">
                        {item.detailMessage ?? "—"}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          ) : null}
        </DialogContent>
      </Dialog>
    </>
  );
}
