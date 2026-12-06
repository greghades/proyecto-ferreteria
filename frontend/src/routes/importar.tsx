import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { Upload, FileSpreadsheet, CheckCircle2 } from "lucide-react";
import { AdminOnly, PageHeader, meta } from "@/components/app/AppShell";
import { useStore, fmtUsd, salePrice, type Product } from "@/lib/store";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent } from "@/components/ui/card";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { toast } from "sonner";

export const Route = createFileRoute("/importar")({
  head: () => meta("Importar Excel", "Carga masiva de productos, precios y stock desde Excel o CSV."),
  component: () => <AdminOnly><Importar /></AdminOnly>,
});

type Raw = Record<string, unknown>;
type Row = { line: number; status: "nuevo" | "actualización" | "sin cambios" | "error"; errors: string[]; changes: string[]; product: Product };

const sample: Raw[] = [
  { sku: "ABR-001", nombre: "Abrazadera metálica 1/2\"", categoria: "Abrazaderas", stock: 300, costo: 0.2, margen: 45 },
  { sku: "BIS-002", nombre: "Bisagra de libro 4\" acero inox.", categoria: "Bisagras", stock: 85, costo: 1.55, margen: 50 },
  { sku: "ELE-008", nombre: "Caja eléctrica rectangular PVC", categoria: "Material eléctrico", stock: 120, costo: 0.35, margen: 60 },
  { sku: "TOR-007", nombre: "Tornillo madera 10 x 2\" (caja 100)", categoria: "Tornillería", stock: 40, costo: 3.1, margen: 50 },
  { sku: "ANG-001", nombre: "Ángulo de hierro 1\" x 1/8\" (6 m)", categoria: "Ángulos", stock: 28, costo: 9.8, margen: 30 },
  { sku: "", nombre: "Producto sin referencia", categoria: "Varios", stock: 10, costo: 1, margen: 40 },
  { sku: "ELE-009", nombre: "Extensión eléctrica 5 m", categoria: "Material eléctrico", stock: -4, costo: "abc", margen: 45 },
];

function parseCsv(text: string): Raw[] {
  const lines = text.split(/\r?\n/).filter((l) => l.trim());
  const sep = (lines[0] ?? "").includes(";") ? ";" : ",";
  const head = (lines[0] ?? "").split(sep).map((h) => h.trim().toLowerCase());
  return lines.slice(1).map((l) => { const cells = l.split(sep); const o: Raw = {}; head.forEach((h, i) => { o[h] = (cells[i] ?? "").trim(); }); return o; });
}

function Importar() {
  const { products, importProducts } = useStore();
  const [step, setStep] = useState(1);
  const [fileName, setFileName] = useState("");
  const [rows, setRows] = useState<Row[]>([]);
  const [drag, setDrag] = useState(false);

  const analyze = (raw: Raw[], name: string) => {
    const result = raw.map((r, i): Row => {
      const g = (k: string) => r[k] ?? r[k.toUpperCase()] ?? "";
      const sku = String(g("sku")).trim().toUpperCase();
      const stock = Number(g("stock")); const cost = Number(g("costo")); const margin = Number(g("margen"));
      const errors: string[] = [];
      if (!sku) errors.push("SKU vacío");
      if (!String(g("nombre")).trim()) errors.push("Nombre vacío");
      if (Number.isNaN(stock) || stock < 0) errors.push("Stock inválido");
      if (Number.isNaN(cost) || cost <= 0) errors.push("Costo inválido");
      if (Number.isNaN(margin)) errors.push("Margen inválido");
      const old = products.find((p) => p.sku === sku);
      const product: Product = { ...(old ?? { minStock: 10, offerPrice: null, unit: "und" }), sku, name: String(g("nombre")), category: String(g("categoria")) || "Varios", stock, cost, margin } as Product;
      const changes: string[] = [];
      if (old) {
        if (old.cost !== cost) changes.push(`Costo ${fmtUsd(old.cost)} → ${fmtUsd(cost)}`);
        if (old.margin !== margin) changes.push(`Margen ${old.margin}% → ${margin}%`);
        if (old.stock !== stock) changes.push(`Stock ${old.stock} → ${stock}`);
        if (old.name !== product.name) changes.push("Nombre");
      }
      return { line: i + 2, errors, changes, product, status: errors.length ? "error" : !old ? "nuevo" : changes.length ? "actualización" : "sin cambios" };
    });
    setRows(result); setFileName(name); setStep(2);
  };

  const onFile = async (file: File) => {
    try {
      if (file.name.toLowerCase().endsWith(".csv")) return analyze(parseCsv(await file.text()), file.name);
      const XLSX = await import("xlsx");
      const wb = XLSX.read(await file.arrayBuffer());
      const sheet = wb.Sheets[wb.SheetNames[0] ?? ""];
      if (!sheet) throw new Error();
      const data = XLSX.utils.sheet_to_json<Raw>(sheet).map((r) => Object.fromEntries(Object.entries(r).map(([k, v]) => [k.toLowerCase().trim(), v])));
      analyze(data, file.name);
    } catch { toast.error("No se pudo leer el archivo"); }
  };

  const valid = rows.filter((r) => r.status === "nuevo" || r.status === "actualización");
  const count = (s: Row["status"]) => rows.filter((r) => r.status === s).length;
  const tone: Record<Row["status"], string> = { nuevo: "bg-success text-success-foreground", actualización: "bg-primary text-primary-foreground", "sin cambios": "bg-muted text-muted-foreground", error: "bg-destructive text-destructive-foreground" };

  return (
    <>
      <PageHeader title="Importación masiva" subtitle="Columnas esperadas: sku, nombre, categoria, stock, costo, margen" />
      <ol className="mb-6 flex gap-2 text-sm">{["Subir archivo", "Vista previa", "Confirmar"].map((s, i) => (
        <li key={s} className={`flex items-center gap-2 rounded-full border px-3 py-1 ${step === i + 1 ? "border-primary bg-primary text-primary-foreground" : step > i + 1 ? "border-primary text-primary" : "text-muted-foreground"}`}><span className="font-semibold">{i + 1}</span>{s}</li>))}</ol>

      {step === 1 && (
        <Card><CardContent className="p-6">
          <label onDragOver={(e) => { e.preventDefault(); setDrag(true); }} onDragLeave={() => setDrag(false)} onDrop={(e) => { e.preventDefault(); setDrag(false); const f = e.dataTransfer.files[0]; if (f) void onFile(f); }}
            className={`flex cursor-pointer flex-col items-center justify-center gap-3 rounded-lg border-2 border-dashed p-12 text-center transition-colors ${drag ? "border-primary bg-accent" : "border-border"}`}>
            <Upload className="size-10 text-muted-foreground" />
            <p className="font-medium">Arrastra tu archivo .xlsx o .csv aquí</p><p className="text-sm text-muted-foreground">o haz clic para seleccionarlo</p>
            <input type="file" accept=".xlsx,.xls,.csv" className="hidden" onChange={(e) => { const f = e.target.files?.[0]; if (f) void onFile(f); }} />
          </label>
          <div className="mt-4 flex justify-center"><Button variant="outline" onClick={() => analyze(sample, "productos_prueba.xlsx")}><FileSpreadsheet className="size-4" />Simular carga de archivo de prueba</Button></div>
        </CardContent></Card>
      )}

      {step === 2 && (
        <>
          <div className="mb-4 flex flex-wrap items-center gap-2 text-sm"><span className="font-medium">{fileName}</span>
            <Badge className={tone.nuevo}>{count("nuevo")} nuevos</Badge><Badge className={tone["actualización"]}>{count("actualización")} actualizaciones</Badge><Badge className={tone["sin cambios"]}>{count("sin cambios")} sin cambios</Badge><Badge className={tone.error}>{count("error")} con errores</Badge></div>
          <Card className="p-0"><Table><TableHeader><TableRow><TableHead>Fila</TableHead><TableHead>Estado</TableHead><TableHead>SKU</TableHead><TableHead>Nombre</TableHead><TableHead className="text-right">Stock</TableHead><TableHead className="text-right">Costo</TableHead><TableHead className="text-right">Precio venta</TableHead><TableHead>Detalle</TableHead></TableRow></TableHeader>
            <TableBody>{rows.map((r) => (
              <TableRow key={r.line} className={r.status === "error" ? "bg-destructive/5" : r.status === "nuevo" ? "bg-success/5" : r.status === "actualización" ? "bg-accent/50" : ""}>
                <TableCell>{r.line}</TableCell><TableCell><Badge className={`capitalize ${tone[r.status]}`}>{r.status}</Badge></TableCell><TableCell className="font-mono text-xs">{r.product.sku || "—"}</TableCell><TableCell>{r.product.name}</TableCell>
                <TableCell className="text-right tabular-nums">{String(r.product.stock)}</TableCell><TableCell className="text-right tabular-nums">{Number.isNaN(r.product.cost) ? "—" : fmtUsd(r.product.cost)}</TableCell>
                <TableCell className="text-right tabular-nums">{r.status === "error" ? "—" : fmtUsd(salePrice(r.product))}</TableCell>
                <TableCell className={`text-xs ${r.status === "error" ? "text-destructive" : "text-muted-foreground"}`}>{r.status === "error" ? r.errors.join(", ") : r.changes.join(" · ")}</TableCell></TableRow>))}</TableBody></Table></Card>
          <div className="mt-4 flex justify-end gap-2"><Button variant="outline" onClick={() => setStep(1)}>Cambiar archivo</Button>
            <Button disabled={!valid.length} onClick={() => { importProducts(valid.map((r) => r.product)); setStep(3); toast.success("Importación completada"); }}>Confirmar importación ({valid.length} filas)</Button></div>
        </>
      )}

      {step === 3 && (
        <Card><CardContent className="flex flex-col items-center gap-3 p-12 text-center">
          <CheckCircle2 className="size-12 text-success" /><h2 className="text-lg font-semibold">Importación completada</h2>
          <p className="text-sm text-muted-foreground">{count("nuevo")} productos creados y {count("actualización")} actualizados. {count("error")} filas con errores se omitieron.</p>
          <Button onClick={() => { setRows([]); setStep(1); }}>Nueva importación</Button>
        </CardContent></Card>
      )}
    </>
  );
}
