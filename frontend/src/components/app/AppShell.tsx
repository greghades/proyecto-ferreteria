import { Link, useRouterState } from "@tanstack/react-router";
import { useState, type ReactNode } from "react";
import { LayoutDashboard, Search, Boxes, FileSpreadsheet, ShoppingCart, Truck, Wrench, Pencil, ShieldCheck, User } from "lucide-react";
import { useStore, fmtVes } from "@/lib/store";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogFooter, DialogDescription } from "@/components/ui/dialog";
import { toast } from "sonner";

const nav = [
  { to: "/", label: "Dashboard", icon: LayoutDashboard, admin: true },
  { to: "/catalogo", label: "Catálogo y precios", icon: Search, admin: false },
  { to: "/pos", label: "Punto de venta", icon: ShoppingCart, admin: false },
  { to: "/inventario", label: "Inventario y kardex", icon: Boxes, admin: true },
  { to: "/importar", label: "Importar Excel", icon: FileSpreadsheet, admin: true },
  { to: "/compras", label: "Compras y proveedores", icon: Truck, admin: true },
] as const;

export function RateDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const { rate, setRate } = useStore();
  const [val, setVal] = useState(String(rate));
  return (
    <Dialog open={open} onOpenChange={(o) => { setVal(String(rate)); onOpenChange(o); }}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Actualizar tasa de cambio</DialogTitle>
          <DialogDescription>Todos los precios en VES se recalculan al instante.</DialogDescription>
        </DialogHeader>
        <label className="text-sm font-medium">Bs. por 1 USD</label>
        <Input type="number" step="0.01" value={val} onChange={(e) => setVal(e.target.value)} aria-label="Nueva tasa" />
        <DialogFooter>
          <Button onClick={() => { const n = Number(val); if (!(n > 0)) { toast.error("Tasa inválida"); return; }; setRate(n); onOpenChange(false); toast.success(`Tasa actualizada a ${fmtVes(n)}`); }}>Guardar tasa</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

export function AppShell({ children }: { children: ReactNode }) {
  const { role, setRole, rate } = useStore();
  const [rateOpen, setRateOpen] = useState(false);
  const path = useRouterState({ select: (s) => s.location.pathname });
  const items = nav.filter((n) => role === "admin" || !n.admin);
  return (
    <div className="flex min-h-screen bg-background">
      <aside className="hidden w-60 shrink-0 flex-col bg-sidebar text-sidebar-foreground md:flex">
        <div className="flex items-center gap-2 px-5 py-5">
          <div className="flex size-9 items-center justify-center rounded-md bg-sidebar-primary text-sidebar-primary-foreground"><Wrench className="size-5" /></div>
          <div><p className="font-semibold leading-tight">Ferretería El Tornillo</p><p className="text-xs opacity-70">Gestión integral</p></div>
        </div>
        <nav className="flex flex-col gap-1 px-3">
          {items.map((n) => {
            const active = n.to === "/" ? path === "/" : path.startsWith(n.to);
            return (
              <Link key={n.to} to={n.to} className={`flex items-center gap-3 rounded-md px-3 py-2 text-sm transition-colors ${active ? "bg-sidebar-accent text-sidebar-accent-foreground font-medium" : "opacity-80 hover:bg-sidebar-accent/60 hover:opacity-100"}`}>
                <n.icon className="size-4" />{n.label}
              </Link>
            );
          })}
        </nav>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-10 flex flex-wrap items-center justify-between gap-3 border-b bg-card px-6 py-3">
          <div className="flex rounded-md border bg-muted p-1 text-sm" role="group" aria-label="Selector de rol">
            <button onClick={() => setRole("admin")} className={`flex items-center gap-1.5 rounded px-3 py-1.5 ${role === "admin" ? "bg-primary text-primary-foreground shadow-xs" : "text-muted-foreground"}`}><ShieldCheck className="size-4" />Vista Administrador</button>
            <button onClick={() => setRole("operador")} className={`flex items-center gap-1.5 rounded px-3 py-1.5 ${role === "operador" ? "bg-primary text-primary-foreground shadow-xs" : "text-muted-foreground"}`}><User className="size-4" />Vista Operador</button>
          </div>
          <div className="flex items-center gap-2 rounded-md border bg-secondary px-3 py-1.5 text-sm">
            <span className="text-muted-foreground">Tasa USD → VES</span>
            <span className="font-semibold tabular-nums">{fmtVes(rate)}</span>
            {role === "admin" && <Button size="icon" variant="ghost" className="size-7" onClick={() => setRateOpen(true)} aria-label="Editar tasa"><Pencil className="size-3.5" /></Button>}
          </div>
        </header>
        <nav className="flex gap-1 overflow-x-auto border-b bg-card px-3 py-2 md:hidden">
          {items.map((n) => <Link key={n.to} to={n.to} className="whitespace-nowrap rounded px-3 py-1.5 text-sm text-muted-foreground" activeProps={{ className: "bg-secondary text-foreground" }} activeOptions={{ exact: n.to === "/" }}>{n.label}</Link>)}
        </nav>
        <main className="flex-1 p-6">{children}</main>
      </div>
      <RateDialog open={rateOpen} onOpenChange={setRateOpen} />
    </div>
  );
}

export function AdminOnly({ children }: { children: ReactNode }) {
  const { role } = useStore();
  if (role === "admin") return <>{children}</>;
  return (
    <div className="mx-auto mt-20 max-w-md rounded-lg border bg-card p-8 text-center">
      <ShieldCheck className="mx-auto size-10 text-muted-foreground" />
      <h1 className="mt-3 text-lg font-semibold">Acceso restringido</h1>
      <p className="mt-1 text-sm text-muted-foreground">Este módulo es solo para administradores. Como operador puedes consultar el catálogo y registrar ventas.</p>
      <div className="mt-5 flex justify-center gap-2">
        <Button asChild variant="outline"><Link to="/catalogo">Ir al catálogo</Link></Button>
        <Button asChild><Link to="/pos">Ir al punto de venta</Link></Button>
      </div>
    </div>
  );
}

export function PageHeader({ title, subtitle, children }: { title: string; subtitle?: string; children?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div><h1 className="text-2xl font-semibold tracking-tight">{title}</h1>{subtitle && <p className="text-sm text-muted-foreground">{subtitle}</p>}</div>
      {children}
    </div>
  );
}

export const meta = (title: string, description: string) => ({
  meta: [
    { title: `${title} · Ferretería El Tornillo` },
    { name: "description", content: description },
    { property: "og:title", content: `${title} · Ferretería El Tornillo` },
    { property: "og:description", content: description },
    { property: "og:type", content: "website" },
    { name: "twitter:card", content: "summary" },
  ],
});
