import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { Trash2 } from "lucide-react";
import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { useStore, fmtUsd, salePrice, type PurchaseLine } from "@/lib/store";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { toast } from "sonner";

export const Route = createFileRoute("/compras")({
  head: () => meta("Compras y proveedores", "Registro de compras e ingreso de mercancía por proveedor."),
  component: () => <AdminOnly><Compras /></AdminOnly>,
});
const sel = "h-9 w-full rounded-md border border-input bg-card px-3 text-sm";

function Compras() {
  const { suppliers, products, purchases, registerPurchase, addSupplier } = useStore();
  const [supplierId, setSupplierId] = useState("");
  const [invoice, setInvoice] = useState("");
  const [lines, setLines] = useState<PurchaseLine[]>([]);
  const [sku, setSku] = useState(""); const [qty, setQty] = useState(""); const [cost, setCost] = useState("");
  const [updateCosts, setUpdateCosts] = useState(true);
  const [ns, setNs] = useState({ name: "", rif: "", phone: "", contact: "" });
  const total = lines.reduce((a, l) => a + l.qty * l.unitCost, 0);
  const addLine = () => {
    if (!sku || !(Number(qty) > 0) || !(Number(cost) > 0)) { toast.error("Completa producto, cantidad y costo"); return; }
    setLines((l) => [...l.filter((x) => x.sku !== sku), { sku, qty: Number(qty), unitCost: Number(cost) }]); setSku(""); setQty(""); setCost("");
  };
  const submit = () => {
    if (!supplierId || !invoice.trim() || !lines.length) { toast.error("Proveedor, factura y productos son obligatorios"); return; }
    registerPurchase(Number(supplierId), invoice, lines, updateCosts);
    toast.success("Compra registrada y stock actualizado"); setLines([]); setInvoice("");
  };
  return (
    <>
      <PageHeader title="Compras y proveedores" subtitle="Ingreso de mercancía al inventario" />
      <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_380px]">
        <Card><CardHeader><CardTitle className="text-base">Registrar compra</CardTitle></CardHeader><CardContent className="space-y-3 text-sm">
          <div className="grid gap-3 sm:grid-cols-2">
            <select className={sel} value={supplierId} onChange={(e) => setSupplierId(e.target.value)} aria-label="Proveedor"><option value="">Proveedor…</option>{suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}</select>
            <Input placeholder="N° de factura" value={invoice} onChange={(e) => setInvoice(e.target.value)} /></div>
          <div className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_90px_110px_auto]">
            <select className={sel} value={sku} onChange={(e) => { setSku(e.target.value); setCost(String(products.find((p) => p.sku === e.target.value)?.cost ?? "")); }} aria-label="Producto"><option value="">Producto…</option>{products.map((p) => <option key={p.sku} value={p.sku}>{p.sku} — {p.name}</option>)}</select>
            <Input type="number" placeholder="Cant." value={qty} onChange={(e) => setQty(e.target.value)} /><Input type="number" step="0.01" placeholder="Costo unit." value={cost} onChange={(e) => setCost(e.target.value)} /><Button onClick={addLine}>Agregar</Button></div>
          <Table><TableHeader><TableRow><TableHead>Producto</TableHead><TableHead className="text-right">Cant.</TableHead><TableHead className="text-right">Costo ant. → nuevo</TableHead><TableHead className="text-right">Nuevo precio</TableHead><TableHead className="text-right">Subtotal</TableHead><TableHead /></TableRow></TableHeader>
            <TableBody>{lines.map((l) => { const p = products.find((x) => x.sku === l.sku); return (
              <TableRow key={l.sku}><TableCell>{p?.name}</TableCell><TableCell className="text-right">{l.qty}</TableCell><TableCell className="text-right tabular-nums">{fmtUsd(p?.cost ?? 0)} → {fmtUsd(l.unitCost)}</TableCell>
                <TableCell className="text-right tabular-nums">{fmtUsd(salePrice({ cost: updateCosts ? l.unitCost : p?.cost ?? 0, margin: p?.margin ?? 0 }))}</TableCell><TableCell className="text-right tabular-nums">{fmtUsd(l.qty * l.unitCost)}</TableCell>
                <TableCell><Button size="icon" variant="ghost" onClick={() => setLines((ls) => ls.filter((x) => x.sku !== l.sku))} aria-label="Quitar"><Trash2 className="size-4" /></Button></TableCell></TableRow>); })}</TableBody></Table>
          <label className="flex items-center gap-2"><input type="checkbox" className="size-4 accent-primary" checked={updateCosts} onChange={(e) => setUpdateCosts(e.target.checked)} />Actualizar costo de compra y recalcular precio de venta según margen</label>
          <div className="flex items-center justify-between border-t pt-3"><span className="font-semibold">Total: {fmtUsd(total)}</span><Button onClick={submit}>Confirmar compra</Button></div>
        </CardContent></Card>
        <div className="space-y-6">
          <Card><CardHeader><CardTitle className="text-base">Proveedores</CardTitle></CardHeader><CardContent className="space-y-2 text-sm">
            {suppliers.map((s) => <div key={s.id} className="rounded border p-2"><p className="font-medium">{s.name}</p><p className="text-xs text-muted-foreground">{s.rif} · {s.contact} · {s.phone}</p></div>)}
            <div className="grid grid-cols-2 gap-2 pt-2">{(["name", "rif", "contact", "phone"] as const).map((k) => <Input key={k} placeholder={{ name: "Nombre", rif: "RIF", contact: "Contacto", phone: "Teléfono" }[k]} value={ns[k]} onChange={(e) => setNs({ ...ns, [k]: e.target.value })} />)}</div>
            <Button variant="outline" className="w-full" onClick={() => { if (!ns.name.trim()) { toast.error("Nombre obligatorio"); return; } addSupplier(ns); setNs({ name: "", rif: "", phone: "", contact: "" }); toast.success("Proveedor agregado"); }}>Agregar proveedor</Button>
          </CardContent></Card>
          <Card><CardHeader><CardTitle className="text-base">Compras registradas</CardTitle></CardHeader><CardContent className="space-y-2 text-sm">
            {purchases.length === 0 && <p className="text-muted-foreground">Aún no hay compras en esta sesión.</p>}
            {[...purchases].reverse().map((p) => <div key={p.id} className="flex justify-between rounded border p-2"><span>Fact. {p.invoice} · {suppliers.find((s) => s.id === p.supplierId)?.name}</span><span className="tabular-nums">{fmtUsd(p.total)}</span></div>)}
          </CardContent></Card>
        </div>
      </div>
    </>
  );
}
