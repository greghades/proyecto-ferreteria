import { useQuery } from "@tanstack/react-query";
import { Link, useNavigate, useRouterState } from "@tanstack/react-router";
import { useEffect, useState, type ReactNode } from "react";
import {
  LayoutDashboard,
  Search,
  Boxes,
  FileSpreadsheet,
  ShoppingCart,
  CreditCard,
  Truck,
  Pencil,
  ShieldCheck,
  User,
  LogOut,
  RefreshCw,
  History,
  Bot,
  Bell,
} from "lucide-react";
import { useOptionalAuth } from "@/lib/auth";
import { useStore, fmtVes } from "@/lib/store";
import { ApiError, fetchAdminNotifications, fetchExchangeRateHistory } from "@/services/api";
import { BrandLogo } from "@/components/app/BrandLogo";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
  DialogDescription,
} from "@/components/ui/dialog";
import { toast } from "sonner";

const nav = [
  { to: "/", label: "Dashboard", icon: LayoutDashboard, admin: true },
  { to: "/catalogo", label: "Catálogo y precios", icon: Search, admin: false },
  { to: "/pos", label: "Punto de venta", icon: ShoppingCart, admin: false },
  { to: "/cobrar", label: "Cuentas por cobrar", icon: CreditCard, admin: false },
  { to: "/inventario", label: "Inventario y kardex", icon: Boxes, admin: true },
  { to: "/importar", label: "Importar Excel", icon: FileSpreadsheet, admin: true },
  { to: "/compras", label: "Compras y proveedores", icon: Truck, admin: true },
  { to: "/asistente", label: "Asistente IA", icon: Bot, admin: true },
] as const;

export function RateDialog({
  open,
  onOpenChange,
  isAdmin = true,
}: {
  open: boolean;
  onOpenChange: (o: boolean) => void;
  isAdmin?: boolean;
}) {
  const auth = useOptionalAuth();
  const { rate, setRate } = useStore();
  const [val, setVal] = useState(String(rate));
  const [saving, setSaving] = useState(false);
  const [syncingBcv, setSyncingBcv] = useState(false);
  const currentSource = auth?.exchangeRate?.source ?? "MANUAL";

  const historyQuery = useQuery({
    queryKey: ["exchange-rate-history", auth?.exchangeRate?.id ?? null],
    queryFn: fetchExchangeRateHistory,
    enabled: open && Boolean(auth),
  });

  useEffect(() => {
    if (open) {
      setVal(String(rate));
    }
  }, [open, rate]);

  const handleSaveManual = async () => {
    const n = Number(val);
    if (!Number.isFinite(n) || n <= 0) {
      toast.error("Tasa inválida. Debe ser mayor que cero.");
      return;
    }

    if (!auth) {
      setRate(n);
      onOpenChange(false);
      toast.success(`Tasa actualizada a ${fmtVes(n)}`);
      return;
    }

    setSaving(true);
    try {
      const updated = await auth.saveManualRate(n);
      setRate(updated.rateVesPerUsd);
      onOpenChange(false);
      toast.success(`Tasa manual actualizada a ${fmtVes(updated.rateVesPerUsd)}`);
    } catch (err) {
      const msg =
        err instanceof ApiError
          ? err.message
          : "No se pudo guardar la tasa manual en el servidor.";
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleSyncBcv = async () => {
    if (!auth) return;
    setSyncingBcv(true);
    try {
      const res = await auth.syncBcvRate();
      if (res.synced && res.currentRate) {
        setRate(res.currentRate.rateVesPerUsd);
        setVal(String(res.currentRate.rateVesPerUsd));
        toast.success(`Tasa BCV sincronizada: ${fmtVes(res.currentRate.rateVesPerUsd)}`);
        onOpenChange(false);
      } else {
        toast.warning(
          `${res.message} Puedes ingresar la tasa manualmente.`,
        );
      }
    } catch (err) {
      const msg =
        err instanceof ApiError
          ? err.message
          : "Error consultando la tasa BCV. Intenta ingresarla manualmente.";
      toast.error(msg);
    } finally {
      setSyncingBcv(false);
    }
  };

  const busy = saving || syncingBcv;

  return (
    <Dialog
      open={open}
      onOpenChange={(o) => {
        if (!busy) {
          setVal(String(rate));
          onOpenChange(o);
        }
      }}
    >
      <DialogContent>
        <DialogHeader>
          <DialogTitle>
            {isAdmin ? "Tasa de cambio USD → VES" : "Historial de tasa USD → VES"}
          </DialogTitle>
          <DialogDescription>
            {isAdmin
              ? "Registra una tasa manual o consulta el BCV oficial (si no hay Internet se conserva la última tasa guardada)."
              : "Consulta la tasa vigente y el historial de tasas registradas por día."}
          </DialogDescription>
        </DialogHeader>
        {isAdmin && (
          <div className="space-y-3">
            <div className="space-y-2">
              <label htmlFor="manual-rate-input" className="text-sm font-medium">
                Bs. por 1 USD
              </label>
              <Input
                id="manual-rate-input"
                type="number"
                step="0.0001"
                min="0.0001"
                value={val}
                onChange={(e) => setVal(e.target.value)}
                aria-label="Nueva tasa"
                disabled={busy}
              />
            </div>
            <DialogFooter className="flex flex-wrap gap-2 sm:justify-between">
              {auth && (
                <Button
                  type="button"
                  variant="outline"
                  onClick={handleSyncBcv}
                  disabled={busy}
                >
                  <RefreshCw className={`mr-1.5 size-4 ${syncingBcv ? "animate-spin" : ""}`} />
                  {syncingBcv
                    ? "Consultando BCV…"
                    : currentSource === "MANUAL"
                      ? "Consultar BCV oficial"
                      : "Consultar BCV"}
                </Button>
              )}
              <Button type="button" onClick={handleSaveManual} disabled={busy}>
                {saving ? "Guardando…" : "Guardar tasa"}
              </Button>
            </DialogFooter>
          </div>
        )}
        {auth && (
          <div className="space-y-2 border-t pt-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-medium">Historial diario de tasas</h3>
              <span className="text-xs text-muted-foreground">Más recientes primero</span>
            </div>
            <div className="max-h-48 overflow-y-auto rounded-md border">
              {historyQuery.isLoading ? (
                <p className="p-3 text-center text-xs text-muted-foreground">
                  Cargando historial…
                </p>
              ) : (historyQuery.data ?? []).length === 0 ? (
                <p className="p-3 text-center text-xs text-muted-foreground">
                  Sin registros históricos disponibles.
                </p>
              ) : (
                <table className="w-full text-xs">
                  <thead className="sticky top-0 bg-muted/70 text-muted-foreground">
                    <tr>
                      <th className="px-3 py-1.5 text-left font-medium">Fecha</th>
                      <th className="px-3 py-1.5 text-left font-medium">Fuente</th>
                      <th className="px-3 py-1.5 text-right font-medium">Tasa</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y">
                    {(historyQuery.data ?? []).map((item) => (
                      <tr key={item.id}>
                        <td className="px-3 py-1.5 font-mono">{item.referenceDate}</td>
                        <td className="px-3 py-1.5">
                          <Badge variant="outline" className="text-[10px]">
                            {item.source}
                          </Badge>
                        </td>
                        <td className="px-3 py-1.5 text-right font-medium tabular-nums">
                          {fmtVes(item.rateVesPerUsd)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}

export function AppShell({ children }: { children: ReactNode }) {
  const auth = useOptionalAuth();
  const navigate = useNavigate();
  const { role, user, rate } = useStore();
  const [rateOpen, setRateOpen] = useState(false);
  const path = useRouterState({ select: (s) => s.location.pathname });
  const items = nav.filter((n) => role === "admin" || !n.admin);
  const sourceLabel = auth?.exchangeRate?.source ?? "MANUAL";
  const isAdmin = role === "admin";
  const unreadNotifsQuery = useQuery({
    queryKey: ["admin-ai-notifications-badge"],
    queryFn: () => fetchAdminNotifications(true),
    enabled: Boolean(auth && isAdmin),
    refetchInterval: 30000,
  });
  const unreadCount = unreadNotifsQuery.data?.unreadCount ?? 0;

  const handleLogout = async () => {
    auth?.logout();
    await navigate({ to: "/login", replace: true });
  };

  return (
    <div className="flex min-h-screen bg-background">
      <aside className="hidden w-60 shrink-0 flex-col bg-sidebar text-sidebar-foreground md:flex">
        <div className="flex items-center gap-3 border-b border-sidebar-border px-5 py-5">
          <BrandLogo className="size-10" />
          <div>
            <p className="font-semibold leading-tight">Ferretería V&amp;M</p>
            <p className="text-xs opacity-75">Construimos tus sueños</p>
          </div>
        </div>
        <nav className="mt-3 flex flex-col gap-1 px-3">
          {items.map((n) => {
            const active = n.to === "/" ? path === "/" : path.startsWith(n.to);
            return (
              <Link
                key={n.to}
                to={n.to}
                className={`flex items-center gap-3 rounded-md px-3 py-2 text-sm transition-colors ${
                  active
                    ? "bg-sidebar-primary font-medium text-sidebar-primary-foreground shadow-xs"
                    : "opacity-85 hover:bg-sidebar-accent hover:opacity-100"
                }`}
              >
                <n.icon className="size-4" />
                {n.label}
              </Link>
            );
          })}
        </nav>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-10 flex flex-wrap items-center justify-between gap-3 border-b bg-card px-6 py-3">
          <div className="flex items-center gap-2.5 text-sm">
            <div className="flex items-center gap-2 rounded-md border bg-secondary/70 px-3 py-1.5">
              {isAdmin ? (
                <ShieldCheck className="size-4 text-primary" />
              ) : (
                <User className="size-4 text-muted-foreground" />
              )}
              <span className="font-medium text-foreground">{user}</span>
              <Badge variant={isAdmin ? "default" : "secondary"} className="text-xs">
                {isAdmin ? "ADMIN" : "OPERATOR"}
              </Badge>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {isAdmin && auth && (
              <Link
                to="/asistente"
                className="relative flex items-center gap-1.5 rounded-md border bg-secondary px-2.5 py-1.5 text-sm text-foreground transition-colors hover:bg-secondary/80"
                aria-label="Notificaciones y Asistente IA"
              >
                <Bell className="size-4 text-primary" />
                <span className="hidden sm:inline">Alertas</span>
                {unreadCount > 0 && (
                  <Badge variant="destructive" className="px-1.5 py-0 text-[11px]">
                    {unreadCount}
                  </Badge>
                )}
              </Link>
            )}
            <div className="flex items-center gap-2 rounded-md border bg-secondary px-3 py-1.5 text-sm">
              <span className="text-muted-foreground">Tasa USD → VES</span>
              <span className="font-semibold tabular-nums">{fmtVes(rate)}</span>
              <Badge variant="outline" className="text-[11px] font-medium">
                {sourceLabel}
              </Badge>
              {isAdmin ? (
                <Button
                  size="icon"
                  variant="ghost"
                  className="size-7"
                  onClick={() => setRateOpen(true)}
                  aria-label="Editar tasa"
                >
                  <Pencil className="size-3.5" />
                </Button>
              ) : (
                auth && (
                  <Button
                    size="icon"
                    variant="ghost"
                    className="size-7"
                    onClick={() => setRateOpen(true)}
                    aria-label="Ver historial de tasas"
                  >
                    <History className="size-3.5" />
                  </Button>
                )
              )}
            </div>
            {auth && (
              <Button
                variant="outline"
                size="sm"
                onClick={handleLogout}
                aria-label="Cerrar sesión"
              >
                <LogOut className="mr-1.5 size-4" />
                Cerrar sesión
              </Button>
            )}
          </div>
        </header>
        <nav className="flex gap-1 overflow-x-auto border-b bg-card px-3 py-2 md:hidden">
          {items.map((n) => (
            <Link
              key={n.to}
              to={n.to}
              className="whitespace-nowrap rounded px-3 py-1.5 text-sm text-muted-foreground"
              activeProps={{ className: "bg-primary text-primary-foreground font-medium" }}
              activeOptions={{ exact: n.to === "/" }}
            >
              {n.label}
            </Link>
          ))}
        </nav>
        <main className="flex-1 p-6">{children}</main>
      </div>
      <RateDialog open={rateOpen} onOpenChange={setRateOpen} isAdmin={isAdmin} />
    </div>
  );
}

export function AdminOnly({ children }: { children: ReactNode }) {
  const auth = useOptionalAuth();
  if (auth?.isLoading) return null;
  if (auth?.user?.role === "ADMIN") return <>{children}</>;
  return (
    <div className="mx-auto mt-20 max-w-md rounded-lg border bg-card p-8 text-center">
      <ShieldCheck className="mx-auto size-10 text-muted-foreground" />
      <h1 className="mt-3 text-lg font-semibold">Acceso restringido</h1>
      <p className="mt-1 text-sm text-muted-foreground">
        Este módulo es solo para administradores. Como operador puedes consultar el catálogo y
        registrar ventas.
      </p>
      <div className="mt-5 flex justify-center gap-2">
        <Button asChild variant="outline">
          <Link to="/catalogo">Ir al catálogo</Link>
        </Button>
        <Button asChild>
          <Link to="/pos">Ir al punto de venta</Link>
        </Button>
      </div>
    </div>
  );
}

export function PageHeader({
  title,
  subtitle,
  children,
}: {
  title: string;
  subtitle?: string;
  children?: ReactNode;
}) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
        {subtitle && <p className="text-sm text-muted-foreground">{subtitle}</p>}
      </div>
      {children}
    </div>
  );
}

export const meta = (title: string, description: string) => ({
  meta: [
    { title: `${title} · Ferretería V&M` },
    { name: "description", content: description },
    { property: "og:title", content: `${title} · Ferretería V&M` },
    { property: "og:description", content: description },
    { property: "og:type", content: "website" },
    { name: "twitter:card", content: "summary" },
  ],
});
