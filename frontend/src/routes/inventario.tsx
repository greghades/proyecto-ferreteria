import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { StockBadge } from "@/components/app/StockBadge";
import { useStore, fmtDate, type MovementType } from "@/lib/store";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { toast } from "sonner";

export const Route = createFileRoute("/inventario")({
  head: () => meta("Inventario y kardex", "Ajustes, calibraciones de stock e historial de movimientos."),
  component: () => <AdminOnly><Inventario /></AdminOnly>,
});

const reasons = ["Conteo físico", "Merma", "Daño", "Corrección"];
const sel = "h-9 w-full rounded-md border border-input bg-card px-3 text-sm";

function Inventario() {
  const { products, movements, adjustStock } = useStore();
  const [sku, setSku] = useState("");
  const [mode, setMode] = useState<"sumar" | "restar" | "fijar">("sumar");
  const [qty, setQty] = useState("");
  const [reason, setReason] = useState("");
  const [note, setNote] = useState("");
  const [filter, setFilter] = useState<MovementType | "todos">("todos");
  const [q, setQ] = useState("");
  const prod = products.find((p) => p.sku === sku);
  const n = Number(qty);
  const delta = !prod ? 0 : mode === "sumar" ? n : mode === "restar" ? -n : n - prod.stock;
  const submit = () => {
    if (!prod) { toast.error("Selecciona un producto"); return; };
    if (!qty || n < 0 || Number.isNaN(n)) { toast.error("Cantidad inválida"); return; };
    if (!reason) { toast.error("El motivo es obligatorio"); return; };
    if (prod.stock + delta < 0) { toast.error("El stock no puede quedar negativo"); return; };
    adjustStock(prod.sku, delta, note ? `${reason}: ${note}` : reason);
    toast.success(`Stock de ${prod.sku}: ${prod.stock} → ${prod.stock + delta}`);
    setQty(""); setNote(""); setReason("");
  };
  const name = (s: string) => products.find((p) => p.sku === s)?.name ?? s;
  const moves = [...movements].reverse().filter((m) => (filter === "todos" || m.type === filter) && (!q || `${m.sku} ${name(m.sku)}`.toLowerCase().includes(q.toLowerCase())));
  return (
    <>
      <PageHeader title="Control de inventario" subtitle="Ajustes manuales, calibraciones y kardex" />
      <div className="grid gap-6 xl:grid-cols-[380px_minmax(0,1fr)]">
        <Card className="h-fit"><CardHeader><CardTitle className="text-base">Ajuste / calibración</CardTitle></CardHeader>
          <CardContent className="space-y-3 text-sm">
            <label className="block space-y-1"><span className="text-xs font-medium text-muted-foreground">Producto</span>
              <select className={sel} value={sku} onChange={(e) => setSku(e.target.value)}><option value="">Seleccionar…</option>{products.map((p) => <option key={p.sku} value={p.sku}>{p.sku} — {p.name}</option>)}</select></label>
            {prod && <p className="rounded bg-secondary px-3 py-2">Stock actual: <StockBadge p={prod} /></p>}
            <div className="grid grid-cols-3 gap-1">{(["sumar", "restar", "fijar"] as const).map((m) => <Button key={m} size="sm" variant={mode === m ? "default" : "outline"} onClick={() => setMode(m)} className="capitalize">{m === "fijar" ? "Fijar conteo" : m}</Button>)}</div>
            <label className="block space-y-1"><span className="text-xs font-medium text-muted-foreground">{mode === "fijar" ? "Cantidad contada" : "Cantidad"}</span><Input type="number" min={0} value={qty} onChange={(e) => setQty(e.target.value)} /></label>
            <label className="block space-y-1"><span className="text-xs font-medium text-muted-foreground">Motivo (obligatorio)</span>
              <select className={sel} value={reason} onChange={(e) => setReason(e.target.value)}><option value="">Seleccionar motivo…</option>{reasons.map((r) => <option key={r}>{r}</option>)}</select></label>
            <label className="block space-y-1"><span className="text-xs font-medium text-muted-foreground">Observación</span><Input value={note} onChange={(e) => setNote(e.target.value)} placeholder="Opcional" /></label>
            {prod && qty && <p className="text-muted-foreground">Resultado: <b className="text-foreground">{prod.stock} → {prod.stock + delta}</b> ({delta >= 0 ? "+" : ""}{delta})</p>}
            <Button className="w-full" onClick={submit}>Registrar ajuste</Button>
          </CardContent></Card>
        <Card><CardHeader><CardTitle className="text-base">Kardex de movimientos</CardTitle>
          <div className="flex flex-wrap gap-2 pt-2"><Input className="w-56" placeholder="Filtrar por producto…" value={q} onChange={(e) => setQ(e.target.value)} />
            {(["todos", "compra", "venta", "ajuste", "importación"] as const).map((t) => <Button key={t} size="sm" variant={filter === t ? "default" : "outline"} className="capitalize" onClick={() => setFilter(t)}>{t}</Button>)}</div></CardHeader>
          <CardContent><Table><TableHeader><TableRow><TableHead>Fecha</TableHead><TableHead>Producto</TableHead><TableHead>Tipo</TableHead><TableHead className="text-right">Cant.</TableHead><TableHead className="text-right">Stock result.</TableHead><TableHead>Usuario</TableHead><TableHead>Detalle</TableHead></TableRow></TableHeader>
            <TableBody>{moves.map((m) => (
              <TableRow key={m.id}><TableCell className="whitespace-nowrap text-xs text-muted-foreground">{fmtDate(m.date)}</TableCell><TableCell><span className="font-mono text-xs">{m.sku}</span><div className="max-w-48 truncate text-xs text-muted-foreground">{name(m.sku)}</div></TableCell>
                <TableCell><Badge variant="secondary" className="capitalize">{m.type}</Badge></TableCell><TableCell className={`text-right tabular-nums ${m.qty < 0 ? "text-destructive" : "text-success"}`}>{m.qty > 0 ? "+" : ""}{m.qty}</TableCell>
                <TableCell className="text-right tabular-nums font-medium">{m.resulting}</TableCell><TableCell className="text-xs">{m.user}</TableCell><TableCell className="text-xs text-muted-foreground">{m.note}</TableCell></TableRow>))}
              {moves.length === 0 && <TableRow><TableCell colSpan={7} className="py-8 text-center text-muted-foreground">Sin movimientos</TableCell></TableRow>}</TableBody></Table></CardContent></Card>
      </div>
    </>
  );
}
