import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { Plus, Search } from "lucide-react";
import { PageHeader, meta } from "@/components/app/AppShell";
import { StockBadge } from "@/components/app/StockBadge";
import { useStore, fmtUsd, fmtVes, finalPrice, salePrice, type Product } from "@/lib/store";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { toast } from "sonner";

export const Route = createFileRoute("/catalogo")({
  head: () => meta("Catálogo y precios", "Consulta rápida de productos, stock y precios en USD y VES."),
  component: Catalogo,
});

const empty: Product = { sku: "", name: "", category: "", stock: 0, minStock: 0, cost: 0, margin: 40, offerPrice: null, unit: "und" };

function Catalogo() {
  const { products, rate, role } = useStore();
  const [q, setQ] = useState("");
  const [cat, setCat] = useState("Todas");
  const [editing, setEditing] = useState<{ p: Product; isNew: boolean } | null>(null);
  const cats = ["Todas", ...new Set(products.map((p) => p.category))];
  const term = q.toLowerCase().trim();
  const list = products.filter((p) => (cat === "Todas" || p.category === cat) && (!term || [p.sku, p.name, p.category].some((f) => f.toLowerCase().includes(term))));
  const admin = role === "admin";
  return (
    <>
      <PageHeader title="Catálogo y consulta de precios" subtitle={`${list.length} de ${products.length} productos`}>
        {admin && <Button onClick={() => setEditing({ p: empty, isNew: true })}><Plus className="size-4" />Nuevo producto</Button>}
      </PageHeader>
      <div className="mb-4 flex flex-wrap gap-3">
        <div className="relative min-w-64 flex-1"><Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input autoFocus className="pl-9" placeholder="Buscar por nombre, SKU o categoría…" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Buscar productos" /></div>
        <div className="flex flex-wrap gap-1">{cats.map((c) => <Button key={c} size="sm" variant={cat === c ? "default" : "outline"} onClick={() => setCat(c)}>{c}</Button>)}</div>
      </div>
      <Card className="p-0">
        <Table>
          <TableHeader><TableRow><TableHead>SKU</TableHead><TableHead>Nombre</TableHead><TableHead>Categoría</TableHead><TableHead>Stock</TableHead>
            {admin && <TableHead className="text-right">Costo</TableHead>}<TableHead className="text-right">Precio USD</TableHead><TableHead className="text-right">Precio VES</TableHead>{admin && <TableHead />}</TableRow></TableHeader>
          <TableBody>
            {list.map((p) => (
              <TableRow key={p.sku}>
                <TableCell className="font-mono text-xs">{p.sku}</TableCell>
                <TableCell className="font-medium">{p.name} {p.offerPrice !== null && <Badge className="ml-1 bg-warning text-warning-foreground">Oferta</Badge>}</TableCell>
                <TableCell className="text-muted-foreground">{p.category}</TableCell>
                <TableCell><StockBadge p={p} /></TableCell>
                {admin && <TableCell className="text-right tabular-nums text-muted-foreground">{fmtUsd(p.cost)}</TableCell>}
                <TableCell className="text-right tabular-nums font-medium">{p.offerPrice !== null && <span className="mr-1.5 text-xs text-muted-foreground line-through">{fmtUsd(salePrice(p))}</span>}{fmtUsd(finalPrice(p))}</TableCell>
                <TableCell className="text-right tabular-nums">{fmtVes(finalPrice(p) * rate)}</TableCell>
                {admin && <TableCell><Button size="sm" variant="ghost" onClick={() => setEditing({ p, isNew: false })}>Editar</Button></TableCell>}
              </TableRow>
            ))}
            {list.length === 0 && <TableRow><TableCell colSpan={8} className="py-10 text-center text-muted-foreground">Sin resultados para “{q}”</TableCell></TableRow>}
          </TableBody>
        </Table>
      </Card>
      {editing && <ProductDialog key={editing.p.sku || "new"} initial={editing.p} isNew={editing.isNew} onClose={() => setEditing(null)} />}
    </>
  );
}

function ProductDialog({ initial, isNew, onClose }: { initial: Product; isNew: boolean; onClose: () => void }) {
  const { upsertProduct, products, rate } = useStore();
  const [f, setF] = useState(initial);
  const [hasOffer, setHasOffer] = useState(initial.offerPrice !== null);
  const set = <K extends keyof Product>(k: K, v: Product[K]) => setF((x) => ({ ...x, [k]: v }));
  const preview: Product = { ...f, offerPrice: hasOffer ? f.offerPrice ?? 0 : null };
  const save = () => {
    if (!f.sku.trim() || !f.name.trim()) { toast.error("SKU y nombre son obligatorios"); return; };
    if (f.sku !== initial.sku && products.some((p) => p.sku === f.sku)) { toast.error("Ese SKU ya existe"); return; };
    upsertProduct(preview, isNew ? undefined : initial.sku);
    toast.success(isNew ? "Producto creado" : "Producto actualizado");
    onClose();
  };
  const num = (k: "cost" | "margin" | "stock" | "minStock") => (
    <Input type="number" step="0.01" value={f[k]} onChange={(e) => set(k, Number(e.target.value))} aria-label={k} />
  );
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-w-xl">
        <DialogHeader><DialogTitle>{isNew ? "Nuevo producto" : `Editar ${initial.sku}`}</DialogTitle></DialogHeader>
        <div className="grid grid-cols-2 gap-3 text-sm">
          <Field label="SKU / referencia"><Input value={f.sku} onChange={(e) => set("sku", e.target.value.toUpperCase())} /></Field>
          <Field label="Categoría"><Input value={f.category} onChange={(e) => set("category", e.target.value)} list="cats" /><datalist id="cats">{[...new Set(products.map((p) => p.category))].map((c) => <option key={c} value={c} />)}</datalist></Field>
          <Field label="Nombre" wide><Input value={f.name} onChange={(e) => set("name", e.target.value)} /></Field>
          <Field label="Costo de compra (USD)">{num("cost")}</Field>
          <Field label="Margen de utilidad (%)">{num("margin")}</Field>
          {isNew && <Field label="Stock inicial">{num("stock")}</Field>}
          <Field label="Stock mínimo">{num("minStock")}</Field>
          <Field label="Precio de oferta (USD)" wide>
            <div className="flex items-center gap-2">
              <input type="checkbox" checked={hasOffer} onChange={(e) => setHasOffer(e.target.checked)} id="offer" className="size-4 accent-primary" /><label htmlFor="offer">Activar oferta</label>
              {hasOffer && <Input type="number" step="0.01" className="w-32" value={f.offerPrice ?? ""} onChange={(e) => set("offerPrice", Number(e.target.value))} aria-label="Precio de oferta" />}
            </div>
          </Field>
        </div>
        <div className="grid grid-cols-3 gap-3 rounded-md bg-secondary p-3 text-sm">
          <div><p className="text-xs text-muted-foreground">Precio por margen</p><p className="font-medium tabular-nums">{fmtUsd(salePrice(f))}</p></div>
          <div><p className="text-xs text-muted-foreground">Precio final USD</p><p className="font-semibold tabular-nums">{fmtUsd(finalPrice(preview))}</p></div>
          <div><p className="text-xs text-muted-foreground">Precio final VES</p><p className="font-semibold tabular-nums">{fmtVes(finalPrice(preview) * rate)}</p></div>
        </div>
        <DialogFooter><Button variant="outline" onClick={onClose}>Cancelar</Button><Button onClick={save}>Guardar</Button></DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function Field({ label, wide, children }: { label: string; wide?: boolean; children: React.ReactNode }) {
  return <div className={wide ? "col-span-2 space-y-1" : "space-y-1"}><p className="text-xs font-medium text-muted-foreground">{label}</p>{children}</div>;
}
