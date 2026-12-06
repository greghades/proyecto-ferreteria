import { createFileRoute, Link } from "@tanstack/react-router";
import { useState } from "react";
import { DollarSign, Package, AlertTriangle, RefreshCw } from "lucide-react";
import { AdminOnly, PageHeader, RateDialog, meta } from "@/components/app/AppShell";
import { useStore, fmtUsd, fmtVes, fmtDate } from "@/lib/store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

export const Route = createFileRoute("/")({
  head: () => meta("Dashboard", "Resumen de ventas, stock bajo y tasa de cambio de la ferretería."),
  component: () => <AdminOnly><Dashboard /></AdminOnly>,
});

function Dashboard() {
  const { sales, products, movements, rate } = useStore();
  const [rateOpen, setRateOpen] = useState(false);
  const today = new Date().toISOString().slice(0, 10);
  const todaySales = sales.filter((s) => s.date.startsWith(today));
  const totalUsd = todaySales.reduce((a, s) => a + s.totalUsd, 0);
  const low = products.filter((p) => p.stock <= p.minStock);
  const name = (sku: string) => products.find((p) => p.sku === sku)?.name ?? sku;
  return (
    <>
      <PageHeader title="Dashboard" subtitle="Resumen de la operación del día" />
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Kpi icon={DollarSign} label="Ventas del día" value={fmtUsd(totalUsd)} sub={`${fmtVes(totalUsd * rate)} · ${todaySales.length} ventas`} />
        <Kpi icon={Package} label="Productos en catálogo" value={String(products.length)} sub={`${new Set(products.map((p) => p.category)).size} categorías`} />
        <Kpi icon={AlertTriangle} label="Alertas de stock bajo" value={String(low.length)} sub="En o por debajo del mínimo" warn={low.length > 0} />
        <Card><CardHeader className="pb-2"><CardTitle className="flex items-center gap-2 text-sm font-medium text-muted-foreground"><RefreshCw className="size-4" />Tasa vigente</CardTitle></CardHeader>
          <CardContent><p className="text-2xl font-semibold tabular-nums">{fmtVes(rate)}</p><Button size="sm" variant="outline" className="mt-2" onClick={() => setRateOpen(true)}>Editar y recalcular</Button></CardContent></Card>
      </div>
      <div className="mt-6 grid gap-6 xl:grid-cols-2">
        <Card><CardHeader><CardTitle className="text-base">Últimos movimientos de inventario</CardTitle></CardHeader><CardContent>
          <Table><TableHeader><TableRow><TableHead>Fecha</TableHead><TableHead>Producto</TableHead><TableHead>Tipo</TableHead><TableHead className="text-right">Cant.</TableHead></TableRow></TableHeader>
            <TableBody>{[...movements].reverse().slice(0, 6).map((m) => (
              <TableRow key={m.id}><TableCell className="text-xs text-muted-foreground">{fmtDate(m.date)}</TableCell><TableCell className="max-w-48 truncate">{name(m.sku)}</TableCell><TableCell><Badge variant="secondary" className="capitalize">{m.type}</Badge></TableCell><TableCell className={`text-right tabular-nums ${m.qty < 0 ? "text-destructive" : "text-success"}`}>{m.qty > 0 ? "+" : ""}{m.qty}</TableCell></TableRow>))}</TableBody></Table>
          <Button asChild variant="link" className="px-0"><Link to="/inventario">Ver kardex completo</Link></Button>
        </CardContent></Card>
        <Card><CardHeader><CardTitle className="text-base">Ventas recientes</CardTitle></CardHeader><CardContent>
          <Table><TableHeader><TableRow><TableHead>#</TableHead><TableHead>Fecha</TableHead><TableHead>Pagos</TableHead><TableHead className="text-right">Total</TableHead></TableRow></TableHeader>
            <TableBody>{[...sales].reverse().slice(0, 6).map((s) => (
              <TableRow key={s.id}><TableCell>{s.id}</TableCell><TableCell className="text-xs text-muted-foreground">{fmtDate(s.date)}</TableCell><TableCell className="text-xs">{s.payments.map((p) => p.method).join(" + ")}</TableCell><TableCell className="text-right"><div className="tabular-nums font-medium">{fmtUsd(s.totalUsd)}</div><div className="text-xs text-muted-foreground tabular-nums">{fmtVes(s.totalUsd * s.rate)}</div></TableCell></TableRow>))}</TableBody></Table>
        </CardContent></Card>
      </div>
      {low.length > 0 && <Card className="mt-6"><CardHeader><CardTitle className="text-base">Productos con stock bajo</CardTitle></CardHeader><CardContent className="flex flex-wrap gap-2">
        {low.map((p) => <Badge key={p.sku} variant="outline" className="border-warning">{p.sku} · {p.name} — {p.stock}/{p.minStock}</Badge>)}</CardContent></Card>}
      <RateDialog open={rateOpen} onOpenChange={setRateOpen} />
    </>
  );
}

function Kpi({ icon: Icon, label, value, sub, warn }: { icon: typeof DollarSign; label: string; value: string; sub: string; warn?: boolean }) {
  return (
    <Card className={warn ? "border-warning" : ""}><CardHeader className="pb-2"><CardTitle className="flex items-center gap-2 text-sm font-medium text-muted-foreground"><Icon className="size-4" />{label}</CardTitle></CardHeader>
      <CardContent><p className="text-2xl font-semibold tabular-nums">{value}</p><p className="text-xs text-muted-foreground">{sub}</p></CardContent></Card>
  );
}
