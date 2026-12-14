import { createFileRoute, Link } from "@tanstack/react-router";
import { useMemo, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import {
  DollarSign,
  Package,
  AlertTriangle,
  RefreshCw,
  Receipt,
  Ban,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";
import { AdminOnly, PageHeader, RateDialog, meta } from "@/components/app/AppShell";
import { SaleReceiptDialog } from "@/components/app/SaleReceiptDialog";
import { CancelSaleDialog } from "@/components/app/CancelSaleDialog";
import { useAuth } from "@/lib/auth";
import { fmtUsd, fmtVes, fmtDate } from "@/lib/store";
import {
  fetchAccountsPayable,
  fetchCashDailySummary,
  fetchInventoryMovements,
  fetchLowStockAlerts,
  fetchProducts,
  fetchSaleDetail,
  fetchSales,
  type SaleDetailDto,
  type SaleSummaryDto,
} from "@/services/api";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

export const Route = createFileRoute("/")({
  head: () =>
    meta(
      "Dashboard",
      "Resumen diario de caja, ventas, stock bajo y tasa de cambio de la ferretería.",
    ),
  component: () => (
    <AdminOnly>
      <Dashboard />
    </AdminOnly>
  ),
});

function Dashboard() {
  const queryClient = useQueryClient();
  const { exchangeRate } = useAuth();
  const rate = exchangeRate?.rateVesPerUsd ?? 0;
  const [summaryDate, setSummaryDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [rateOpen, setRateOpen] = useState(false);
  const [receipt, setReceipt] = useState<SaleDetailDto | null>(null);
  const [cancelTarget, setCancelTarget] = useState<SaleSummaryDto | null>(null);

  const { data: cashSummary } = useQuery({
    queryKey: ["cash-summary", summaryDate],
    queryFn: () => fetchCashDailySummary(summaryDate),
  });

  const { data: products = [] } = useQuery({
    queryKey: ["products", "dashboard"],
    queryFn: () => fetchProducts({}),
  });

  const { data: lowStockAlerts = [] } = useQuery({
    queryKey: ["inventory", "low-stock"],
    queryFn: fetchLowStockAlerts,
  });

  const { data: movements = [] } = useQuery({
    queryKey: ["inventory", "movements", "recent"],
    queryFn: () => fetchInventoryMovements({}),
  });

  const { data: sales = [] } = useQuery({
    queryKey: ["sales", "dashboard", summaryDate],
    queryFn: () => fetchSales({ date: summaryDate }),
  });

  const { data: openPayables = [] } = useQuery({
    queryKey: ["accounts-payable", "dashboard"],
    queryFn: () => fetchAccountsPayable({}),
  });

  const apAlerts = useMemo(() => {
    let overdue = 0;
    let dueSoon = 0;
    for (const ap of openPayables) {
      if (ap.status === "UNPAID" || ap.status === "PARTIALLY_PAID") {
        if (ap.overdue) overdue++;
        if (ap.dueSoon) dueSoon++;
      }
    }
    return { overdue, dueSoon };
  }, [openPayables]);

  const categoriesCount = useMemo(
    () => new Set(products.map((p) => p.categoryId)).size,
    [products],
  );

  const openReceiptById = async (saleId: number) => {
    try {
      const detail = await fetchSaleDetail(saleId);
      setReceipt(detail);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "No se pudo cargar el comprobante");
    }
  };

  return (
    <>
      <PageHeader title="Dashboard" subtitle="Resumen de la operación y cuadre diario de caja" />

      {(apAlerts.overdue > 0 || apAlerts.dueSoon > 0) && (
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2 rounded-md border border-amber-400 bg-amber-50 p-3 text-sm text-amber-900">
          <div className="flex items-center gap-2">
            <AlertTriangle className="size-4 shrink-0 text-amber-700" />
            <span>
              Cuentas por Pagar: <strong>{apAlerts.overdue} vencida(s)</strong> y{" "}
              <strong>{apAlerts.dueSoon} próxima(s) a vencer</strong>.
            </span>
          </div>
          <Link to="/compras" className="text-xs font-semibold underline">
            Ir a Compras y CxP →
          </Link>
        </div>
      )}

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Kpi
          icon={DollarSign}
          label="Ventas del día"
          value={fmtUsd(cashSummary?.totalSalesUsd ?? 0)}
          sub={`${fmtVes(cashSummary?.totalSalesVes ?? 0)} · ${cashSummary?.confirmedSalesCount ?? 0} confirmadas${
            (cashSummary?.cancelledSalesCount ?? 0) > 0
              ? ` (${cashSummary?.cancelledSalesCount} anuladas)`
              : ""
          }`}
        />
        <Kpi
          icon={Package}
          label="Productos en catálogo"
          value={String(products.length)}
          sub={`${categoriesCount} categorías activas`}
        />
        <Kpi
          icon={AlertTriangle}
          label="Alertas de stock bajo"
          value={String(lowStockAlerts.length)}
          sub="En o por debajo del mínimo"
          warn={lowStockAlerts.length > 0}
        />
        <Card>
          <CardHeader className="pb-2">
            <CardTitle className="flex items-center gap-2 text-sm font-medium text-muted-foreground">
              <RefreshCw className="size-4" />
              Tasa vigente
            </CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-semibold tabular-nums">{fmtVes(rate)}</p>
            <Button
              size="sm"
              variant="outline"
              className="mt-2"
              onClick={() => setRateOpen(true)}
            >
              Editar y recalcular
            </Button>
          </CardContent>
        </Card>
      </div>

      <Card className="mt-6">
        <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle className="flex items-center gap-2 text-base">
              <Wallet className="size-4 text-primary" />
              Resumen Diario de Caja
            </CardTitle>
            <p className="text-xs text-muted-foreground">
              Consolidado de cobros confirmados por moneda y método de pago (snapshots históricos)
            </p>
          </div>
          <div className="flex items-center gap-2">
            <label htmlFor="cash-summary-date" className="text-xs text-muted-foreground">
              Fecha:
            </label>
            <Input
              id="cash-summary-date"
              aria-label="Fecha de resumen de caja"
              type="date"
              className="h-8 w-40 text-xs"
              value={summaryDate}
              onChange={(e) => setSummaryDate(e.target.value)}
            />
          </div>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="rounded-md border bg-muted/30 p-3">
              <p className="text-xs text-muted-foreground">Cobrado en USD</p>
              <p className="text-lg font-semibold tabular-nums">
                {fmtUsd(cashSummary?.totalCollectedUsd ?? 0)}
              </p>
            </div>
            <div className="rounded-md border bg-muted/30 p-3">
              <p className="text-xs text-muted-foreground">Cobrado en VES</p>
              <p className="text-lg font-semibold tabular-nums">
                {fmtVes(cashSummary?.totalCollectedVes ?? 0)}
              </p>
            </div>
            <div className="rounded-md border bg-muted/30 p-3">
              <p className="text-xs text-muted-foreground">Equivalente total cobrado (USD)</p>
              <p className="text-lg font-semibold tabular-nums">
                {fmtUsd(cashSummary?.totalCollectedReferenceUsd ?? 0)}
              </p>
            </div>
          </div>

          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Método de pago</TableHead>
                <TableHead>Moneda</TableHead>
                <TableHead className="text-right">Operaciones</TableHead>
                <TableHead className="text-right">Monto original</TableHead>
                <TableHead className="text-right">Equivalente USD</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {(cashSummary?.byPaymentMethod ?? []).map((m) => (
                <TableRow key={m.paymentMethodId}>
                  <TableCell className="font-medium">{m.paymentMethodName}</TableCell>
                  <TableCell>
                    <Badge variant="secondary">{m.currency}</Badge>
                  </TableCell>
                  <TableCell className="text-right tabular-nums">{m.paymentCount}</TableCell>
                  <TableCell className="text-right tabular-nums">
                    {m.currency === "USD"
                      ? fmtUsd(m.totalOriginalAmount)
                      : fmtVes(m.totalOriginalAmount)}
                  </TableCell>
                  <TableCell className="text-right font-medium tabular-nums">
                    {fmtUsd(m.totalReferenceUsd)}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <div className="mt-6 grid gap-6 xl:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle className="text-base">Últimos movimientos de inventario</CardTitle>
          </CardHeader>
          <CardContent>
            {movements.length === 0 ? (
              <p className="py-4 text-center text-sm text-muted-foreground">
                Sin movimientos registrados.
              </p>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Fecha</TableHead>
                    <TableHead>Producto</TableHead>
                    <TableHead>Tipo</TableHead>
                    <TableHead className="text-right">Cant.</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {movements.slice(0, 6).map((m) => (
                    <TableRow key={m.id}>
                      <TableCell className="text-xs text-muted-foreground">
                        {fmtDate(m.occurredAt)}
                      </TableCell>
                      <TableCell className="max-w-48 truncate">{m.productName}</TableCell>
                      <TableCell>
                        <Badge variant="secondary">{m.movementType}</Badge>
                      </TableCell>
                      <TableCell
                        className={`text-right tabular-nums ${
                          m.quantityBaseSigned < 0 ? "text-destructive" : "text-success"
                        }`}
                      >
                        {m.quantityBaseSigned > 0 ? "+" : ""}
                        {m.quantityBaseSigned} {m.baseUnitAbbreviation}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
            <Button asChild variant="link" className="px-0">
              <Link to="/inventario">Ver kardex completo</Link>
            </Button>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="text-base">Ventas recientes ({summaryDate})</CardTitle>
          </CardHeader>
          <CardContent>
            {sales.length === 0 ? (
              <p className="py-4 text-center text-sm text-muted-foreground">
                No hay ventas registradas para esta fecha.
              </p>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Nro.</TableHead>
                    <TableHead>Estado</TableHead>
                    <TableHead className="text-right">Total</TableHead>
                    <TableHead className="text-right">Acciones</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {sales.slice(0, 8).map((s) => (
                    <TableRow key={s.id}>
                      <TableCell>
                        <div className="font-mono text-xs font-medium">{s.receiptNumber}</div>
                        <div className="text-[11px] text-muted-foreground">
                          {fmtDate(s.registeredAt)}
                        </div>
                      </TableCell>
                      <TableCell>
                        {s.saleStatus === "CANCELLED" ? (
                          <Badge variant="destructive">Anulada</Badge>
                        ) : (
                          <Badge variant="outline" className="border-emerald-600 text-emerald-700">
                            {s.currency}
                          </Badge>
                        )}
                      </TableCell>
                      <TableCell className="text-right tabular-nums">
                        <div className="font-medium">{fmtUsd(s.totalAmountUsd)}</div>
                        <div className="text-xs text-muted-foreground">
                          {fmtVes(s.totalVes)}
                        </div>
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1">
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => openReceiptById(s.id)}
                          >
                            <Receipt className="size-3.5" />
                            <span className="sr-only">Comprobante</span>
                          </Button>
                          {s.saleStatus === "CONFIRMED" && (
                            <Button
                              size="sm"
                              variant="destructive"
                              onClick={() => setCancelTarget(s)}
                            >
                              <Ban className="size-3.5" />
                              <span className="sr-only">Anular</span>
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

      {lowStockAlerts.length > 0 && (
        <Card className="mt-6">
          <CardHeader>
            <CardTitle className="text-base">Productos con stock bajo</CardTitle>
          </CardHeader>
          <CardContent className="flex flex-wrap gap-2">
            {lowStockAlerts.map((p) => (
              <Badge key={p.productId} variant="outline" className="border-warning">
                {p.productCode} · {p.productName} — {p.currentStock}/{p.minimumStock}{" "}
                {p.baseUnitAbbreviation}
              </Badge>
            ))}
          </CardContent>
        </Card>
      )}

      <RateDialog open={rateOpen} onOpenChange={setRateOpen} />

      <SaleReceiptDialog
        sale={receipt}
        open={!!receipt}
        onOpenChange={(open) => !open && setReceipt(null)}
        canCancel
        onRequestCancel={(sale) => {
          setReceipt(null);
          setCancelTarget({
            id: sale.id,
            receiptNumber: sale.receiptNumber,
            saleDate: sale.saleDate,
            registeredAt: sale.registeredAt,
            currency: sale.currency,
            exchangeRateValue: sale.exchangeRateValue,
            totalOriginalAmount: sale.totalOriginalAmount,
            totalAmountUsd: sale.totalAmountUsd,
            totalVes: sale.totalVes,
            paymentCondition: sale.paymentCondition,
            saleStatus: sale.saleStatus,
            createdByUsername: sale.createdByUsername,
            createdByFullName: sale.createdByFullName,
            itemsCount: sale.items.length,
            cancelledAt: sale.cancelledAt,
            cancellationReason: sale.cancellationReason,
          });
        }}
      />

      <CancelSaleDialog
        sale={cancelTarget}
        open={!!cancelTarget}
        onOpenChange={(open) => !open && setCancelTarget(null)}
        onCancelled={(updated) => {
          setReceipt(updated);
          queryClient.invalidateQueries({ queryKey: ["cash-summary"] });
          queryClient.invalidateQueries({ queryKey: ["sales"] });
          queryClient.invalidateQueries({ queryKey: ["products"] });
          queryClient.invalidateQueries({ queryKey: ["inventory"] });
        }}
      />
    </>
  );
}

function Kpi({
  icon: Icon,
  label,
  value,
  sub,
  warn,
}: {
  icon: typeof DollarSign;
  label: string;
  value: string;
  sub: string;
  warn?: boolean;
}) {
  return (
    <Card className={warn ? "border-warning" : ""}>
      <CardHeader className="pb-2">
        <CardTitle className="flex items-center gap-2 text-sm font-medium text-muted-foreground">
          <Icon className="size-4" />
          {label}
        </CardTitle>
      </CardHeader>
      <CardContent>
        <p className="text-2xl font-semibold tabular-nums">{value}</p>
        <p className="text-xs text-muted-foreground">{sub}</p>
      </CardContent>
    </Card>
  );
}
