import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { Trash2, Plus, Minus } from "lucide-react";
import { PageHeader, meta } from "@/components/app/AppShell";
import { useStore, fmtUsd, fmtVes, finalPrice, methodCurrency, type Payment, type PaymentMethod, type Sale, type SaleLine } from "@/lib/store";
import { paymentSummary } from "@/lib/payments";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogFooter } from "@/components/ui/dialog";
import { toast } from "sonner";

export const Route = createFileRoute("/pos")({
  head: () => meta("Punto de venta", "Ventas al contado con pago mixto en USD y VES."),
  component: Pos,
});

const methods: PaymentMethod[] = ["Efectivo USD", "Zelle USD", "Efectivo VES", "Pago Móvil VES", "Punto de venta VES"];

function Pos() {
  const { products, rate, registerSale } = useStore();
  const [q, setQ] = useState("");
  const [cart, setCart] = useState<SaleLine[]>([]);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [method, setMethod] = useState<PaymentMethod>("Efectivo USD");
  const [amount, setAmount] = useState("");
  const [receipt, setReceipt] = useState<Sale | null>(null);
  const term = q.toLowerCase().trim();
  const results = term ? products.filter((p) => `${p.sku} ${p.name}`.toLowerCase().includes(term)).slice(0, 8) : [];
  const stockOf = (sku: string) => products.find((p) => p.sku === sku)?.stock ?? 0;
  const setQty = (sku: string, qty: number) => {
    if (qty > stockOf(sku)) { toast.error(`Solo hay ${stockOf(sku)} disponibles`); return; }
    setCart((c) => (qty <= 0 ? c.filter((l) => l.sku !== sku) : c.map((l) => (l.sku === sku ? { ...l, qty } : l))));
  };
  const add = (sku: string) => {
    const p = products.find((x) => x.sku === sku); if (!p) return;
    const ex = cart.find((l) => l.sku === sku);
    if (ex) { setQty(sku, ex.qty + 1); return; }
    if (p.stock < 1) { toast.error("Sin stock"); return; }
    setCart((c) => [...c, { sku, name: p.name, qty: 1, price: finalPrice(p) }]);
  };
  const total = +cart.reduce((a, l) => a + l.qty * l.price, 0).toFixed(2);
  const sum = paymentSummary(total, payments, rate);
  const cur = methodCurrency(method);
  const addPayment = () => {
    const n = Number(amount); if (!(n > 0)) { toast.error("Monto inválido"); return; }
    setPayments((p) => [...p, { method, amount: n, currency: cur }]); setAmount("");
  };
  const confirm = () => {
    if (!cart.length) { toast.error("Carrito vacío"); return; }
    if (sum.remainingUsd > 0) { toast.error("Falta saldo por cobrar"); return; }
    setReceipt(registerSale(cart, payments, sum.changeUsd)); setCart([]); setPayments([]);
  };
  return (
    <>
      <PageHeader title="Punto de venta" subtitle="Venta al contado con pago mixto" />
      <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_400px]">
        <div className="space-y-4">
          <div className="relative"><Input autoFocus placeholder="Buscar producto por nombre o SKU…" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Buscar producto" />
            {results.length > 0 && <div className="absolute z-10 mt-1 w-full rounded-md border bg-popover shadow-md">{results.map((p) => (
              <button key={p.sku} onClick={() => { add(p.sku); setQ(""); }} className="flex w-full justify-between px-3 py-2 text-left text-sm hover:bg-accent">
                <span><span className="font-mono text-xs text-muted-foreground">{p.sku}</span> {p.name}</span><span className="tabular-nums">{fmtUsd(finalPrice(p))} · stock {p.stock}</span></button>))}</div>}</div>
          <Card><CardHeader><CardTitle className="text-base">Carrito</CardTitle></CardHeader><CardContent className="space-y-2">
            {cart.length === 0 && <p className="py-6 text-center text-sm text-muted-foreground">Agrega productos con el buscador</p>}
            {cart.map((l) => (
              <div key={l.sku} className="grid grid-cols-[minmax(0,1fr)_auto_auto_auto] items-center gap-3 border-b pb-2 text-sm">
                <div className="min-w-0"><p className="truncate font-medium">{l.name}</p><p className="text-xs text-muted-foreground">{fmtUsd(l.price)} c/u · disp. {stockOf(l.sku)}</p></div>
                <div className="flex items-center gap-1"><Button size="icon" variant="outline" className="size-7" onClick={() => setQty(l.sku, l.qty - 1)} aria-label="Restar"><Minus className="size-3" /></Button>
                  <Input className="h-7 w-16 text-center" type="number" value={l.qty} onChange={(e) => setQty(l.sku, Number(e.target.value))} />
                  <Button size="icon" variant="outline" className="size-7" onClick={() => setQty(l.sku, l.qty + 1)} aria-label="Sumar"><Plus className="size-3" /></Button></div>
                <div className="text-right tabular-nums"><p className="font-medium">{fmtUsd(l.qty * l.price)}</p><p className="text-xs text-muted-foreground">{fmtVes(l.qty * l.price * rate)}</p></div>
                <Button size="icon" variant="ghost" onClick={() => setQty(l.sku, 0)} aria-label="Quitar"><Trash2 className="size-4" /></Button>
              </div>))}
          </CardContent></Card>
        </div>
        <Card className="h-fit"><CardHeader><CardTitle className="text-base">Cobro</CardTitle></CardHeader><CardContent className="space-y-4 text-sm">
          <div className="rounded-md bg-primary p-4 text-primary-foreground"><p className="text-xs opacity-80">Total</p><p className="text-2xl font-semibold tabular-nums">{fmtUsd(total)}</p><p className="tabular-nums opacity-90">{fmtVes(total * rate)}</p></div>
          <div className="space-y-2"><select className="h-9 w-full rounded-md border border-input bg-card px-3" value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)} aria-label="Método de pago">{methods.map((m) => <option key={m}>{m}</option>)}</select>
            <div className="flex gap-2"><Input type="number" step="0.01" placeholder={`Monto en ${cur}`} value={amount} onChange={(e) => setAmount(e.target.value)} aria-label="Monto" />
              <Button variant="outline" onClick={() => setAmount(String(cur === "USD" ? sum.remainingUsd : +(sum.remainingUsd * rate).toFixed(2)))}>Restante</Button><Button onClick={addPayment}>Agregar</Button></div></div>
          {payments.map((p, i) => <div key={i} className="flex justify-between rounded border px-3 py-1.5"><span>{p.method}</span><span className="flex items-center gap-2 tabular-nums">{p.currency === "USD" ? fmtUsd(p.amount) : fmtVes(p.amount)}<button onClick={() => setPayments((ps) => ps.filter((_, j) => j !== i))} aria-label="Quitar pago"><Trash2 className="size-3.5" /></button></span></div>)}
          <div className="space-y-1 border-t pt-3 tabular-nums">
            <div className="flex justify-between"><span>Pagado</span><span>{fmtUsd(sum.paidUsd)} · {fmtVes(sum.paidUsd * rate)}</span></div>
            <div className={`flex justify-between font-semibold ${sum.remainingUsd > 0 ? "text-destructive" : ""}`}><span>Restante</span><span>{fmtUsd(sum.remainingUsd)} · {fmtVes(sum.remainingUsd * rate)}</span></div>
            {sum.changeUsd > 0 && <div className="flex justify-between font-semibold text-success"><span>Vuelto</span><span>{fmtUsd(sum.changeUsd)} · {fmtVes(sum.changeUsd * rate)}</span></div>}
          </div>
          <Button className="w-full" size="lg" onClick={confirm} disabled={!cart.length || sum.remainingUsd > 0}>Confirmar venta</Button>
        </CardContent></Card>
      </div>
      <Dialog open={!!receipt} onOpenChange={(o) => !o && setReceipt(null)}>
        <DialogContent><DialogHeader><DialogTitle>Comprobante de venta #{receipt?.id}</DialogTitle></DialogHeader>
          {receipt && <div className="space-y-2 text-sm tabular-nums">
            <p className="text-xs text-muted-foreground">{receipt.date.replace("T", " ")} · {receipt.user} · Tasa {fmtVes(receipt.rate)}</p>
            {receipt.lines.map((l) => <div key={l.sku} className="flex justify-between"><span>{l.qty} × {l.name}</span><span>{fmtUsd(l.qty * l.price)}</span></div>)}
            <div className="flex justify-between border-t pt-2 font-semibold"><span>Total</span><span>{fmtUsd(receipt.totalUsd)} · {fmtVes(receipt.totalUsd * receipt.rate)}</span></div>
            {receipt.payments.map((p, i) => <div key={i} className="flex justify-between text-muted-foreground"><span>{p.method}</span><span>{p.currency === "USD" ? fmtUsd(p.amount) : fmtVes(p.amount)}</span></div>)}
            {receipt.changeUsd > 0 && <div className="flex justify-between font-medium"><span>Vuelto</span><span>{fmtUsd(receipt.changeUsd)}</span></div>}
            <p className="text-xs text-muted-foreground">Stock descontado del inventario.</p></div>}
          <DialogFooter><Button onClick={() => setReceipt(null)}>Nueva venta</Button></DialogFooter></DialogContent>
      </Dialog>
    </>
  );
}
