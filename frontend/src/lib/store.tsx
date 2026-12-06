import { createContext, useContext, useMemo, useState, type ReactNode } from "react";
import { useOptionalAuth } from "@/lib/auth";

export type Role = "admin" | "operador";
export type Product = {
  sku: string; name: string; category: string; stock: number; minStock: number;
  cost: number; margin: number; offerPrice: number | null; unit: string;
};
export type MovementType = "compra" | "venta" | "ajuste" | "importación";
export type Movement = {
  id: number; date: string; sku: string; type: MovementType; qty: number;
  resulting: number; user: string; note: string;
};
export type PaymentMethod = "Efectivo USD" | "Efectivo VES" | "Pago Móvil VES" | "Punto de venta VES" | "Zelle USD";
export type Payment = { method: PaymentMethod; amount: number; currency: "USD" | "VES" };
export type SaleLine = { sku: string; name: string; qty: number; price: number };
export type Sale = { id: number; date: string; lines: SaleLine[]; totalUsd: number; rate: number; payments: Payment[]; changeUsd: number; user: string };
export type Supplier = { id: number; name: string; rif: string; phone: string; contact: string };
export type PurchaseLine = { sku: string; qty: number; unitCost: number };
export type Purchase = { id: number; date: string; supplierId: number; invoice: string; lines: PurchaseLine[]; total: number };

export const salePrice = (p: Pick<Product, "cost" | "margin">) => +(p.cost * (1 + p.margin / 100)).toFixed(2);
export const finalPrice = (p: Product) => p.offerPrice ?? salePrice(p);
export const fmtUsd = (n: number) => `$${n.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
export const fmtVes = (n: number) => `Bs. ${n.toLocaleString("es-VE", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
export const fmtDate = (iso: string) => iso.replace("T", " ").slice(0, 16);
export const methodCurrency = (m: PaymentMethod): "USD" | "VES" => (m.endsWith("USD") ? "USD" : "VES");

const p = (sku: string, name: string, category: string, stock: number, minStock: number, cost: number, margin: number, offerPrice: number | null = null, unit = "und"): Product =>
  ({ sku, name, category, stock, minStock, cost, margin, offerPrice, unit });

const initialProducts: Product[] = [
  p("ABR-001", "Abrazadera metálica 1/2\"", "Abrazaderas", 240, 50, 0.18, 45),
  p("ABR-002", "Abrazadera metálica 1\"", "Abrazaderas", 180, 50, 0.25, 45),
  p("ABR-003", "Abrazadera sin fin 2\"", "Abrazaderas", 32, 40, 0.42, 40),
  p("ABR-004", "Abrazadera tipo U 3/4\" galvanizada", "Abrazaderas", 95, 30, 0.35, 50, 0.45),
  p("ANG-001", "Ángulo de hierro 1\" x 1/8\" (6 m)", "Ángulos", 28, 10, 9.8, 30),
  p("ANG-002", "Ángulo de hierro 1 1/2\" x 3/16\" (6 m)", "Ángulos", 14, 10, 16.5, 30),
  p("ANG-003", "Ángulo ranurado 1 1/2\" x 2 m", "Ángulos", 6, 12, 7.2, 35),
  p("ANG-004", "Escuadra metálica 3\" con tornillos", "Ángulos", 120, 25, 0.6, 60),
  p("BIS-001", "Bisagra de libro 3\" acero", "Bisagras", 300, 60, 0.55, 55),
  p("BIS-002", "Bisagra de libro 4\" acero inox.", "Bisagras", 85, 40, 1.4, 50, 1.85),
  p("BIS-003", "Bisagra de cazoleta 35 mm cierre suave", "Bisagras", 64, 30, 1.9, 45),
  p("BIS-004", "Bisagra de pivote para puerta pesada", "Bisagras", 9, 10, 6.5, 40),
  p("ELE-001", "Cable THHN #12 AWG (metro)", "Material eléctrico", 850, 200, 0.62, 35, null, "m"),
  p("ELE-002", "Cable THHN #10 AWG (metro)", "Material eléctrico", 420, 150, 0.95, 35, null, "m"),
  p("ELE-003", "Tomacorriente doble 15A blanco", "Material eléctrico", 75, 30, 1.6, 50),
  p("ELE-004", "Interruptor sencillo 15A", "Material eléctrico", 22, 30, 1.2, 50),
  p("ELE-005", "Breaker 1x20A riel DIN", "Material eléctrico", 40, 15, 4.3, 40, 5.5),
  p("ELE-006", "Teipe eléctrico 3M negro", "Material eléctrico", 150, 40, 0.9, 60),
  p("ELE-007", "Bombillo LED 12W E27", "Material eléctrico", 110, 40, 1.15, 70),
  p("TOR-001", "Tornillo drywall 6 x 1\" (caja 100)", "Tornillería", 60, 20, 1.8, 50),
  p("TOR-002", "Tornillo autorroscante 8 x 3/4\" (caja 100)", "Tornillería", 45, 20, 2.4, 50),
  p("TOR-003", "Perno hexagonal 3/8\" x 2\" con tuerca", "Tornillería", 500, 100, 0.22, 60),
  p("TOR-004", "Tirafondo 1/4\" x 2 1/2\"", "Tornillería", 18, 80, 0.15, 65),
  p("TOR-005", "Ramplug plástico 1/4\" (bolsa 100)", "Tornillería", 70, 20, 1.1, 55),
  p("TOR-006", "Arandela plana 3/8\" (bolsa 50)", "Tornillería", 38, 15, 0.85, 55),
];

const initialSuppliers: Supplier[] = [
  { id: 1, name: "Distribuidora Ferrecentro C.A.", rif: "J-30456789-1", phone: "0212-555-1020", contact: "Luis Mendoza" },
  { id: 2, name: "Eléctricos del Valle S.A.", rif: "J-40123456-7", phone: "0241-555-3344", contact: "María Pérez" },
  { id: 3, name: "Tornillos y Fijaciones Caracas", rif: "J-29876543-0", phone: "0212-555-7788", contact: "José Rangel" },
  { id: 4, name: "Aceros Industriales Lara", rif: "J-31234098-5", phone: "0251-555-6060", contact: "Carmen Silva" },
];

const initialMovements: Movement[] = [
  { id: 1, date: "2026-11-29T09:12", sku: "ELE-001", type: "compra", qty: 300, resulting: 880, user: "Administrador", note: "Fact. 00-4521 Eléctricos del Valle" },
  { id: 2, date: "2026-11-29T11:40", sku: "BIS-001", type: "venta", qty: -12, resulting: 300, user: "Operador", note: "Venta #1001" },
  { id: 3, date: "2026-11-29T15:05", sku: "TOR-004", type: "ajuste", qty: -7, resulting: 18, user: "Administrador", note: "Merma" },
  { id: 4, date: "2026-11-30T08:30", sku: "ELE-001", type: "venta", qty: -30, resulting: 850, user: "Operador", note: "Venta #1002" },
];

const initialSales: Sale[] = [
  { id: 1001, date: "2026-11-29T11:40", lines: [{ sku: "BIS-001", name: "Bisagra de libro 3\" acero", qty: 12, price: 0.85 }], totalUsd: 10.2, rate: 245.5, payments: [{ method: "Efectivo USD", amount: 11, currency: "USD" }], changeUsd: 0.8, user: "Operador" },
  { id: 1002, date: "2026-11-30T08:30", lines: [{ sku: "ELE-001", name: "Cable THHN #12 AWG (metro)", qty: 30, price: 0.84 }], totalUsd: 25.2, rate: 246.8, payments: [{ method: "Efectivo USD", amount: 10, currency: "USD" }, { method: "Pago Móvil VES", amount: 3751.36, currency: "VES" }], changeUsd: 0, user: "Operador" },
];

type Store = {
  role: Role; setRole: (r: Role) => void; user: string;
  rate: number; setRate: (r: number) => void;
  products: Product[]; movements: Movement[]; sales: Sale[]; suppliers: Supplier[]; purchases: Purchase[];
  upsertProduct: (p: Product, originalSku?: string) => void;
  adjustStock: (sku: string, delta: number, reason: string) => void;
  registerSale: (lines: SaleLine[], payments: Payment[], changeUsd: number) => Sale;
  registerPurchase: (supplierId: number, invoice: string, lines: PurchaseLine[], updateCosts: boolean) => void;
  importProducts: (rows: Product[]) => void;
  addSupplier: (s: Omit<Supplier, "id">) => void;
};

const Ctx = createContext<Store | null>(null);
const nowIso = () => { const d = new Date(); const z = (n: number) => String(n).padStart(2, "0"); return `${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())}T${z(d.getHours())}:${z(d.getMinutes())}`; };

export function StoreProvider({ children }: { children: ReactNode }) {
  const auth = useOptionalAuth();
  const [localRole, setLocalRole] = useState<Role>("admin");
  const [localRate, setLocalRate] = useState(60);
  const [products, setProducts] = useState(initialProducts);
  const [movements, setMovements] = useState(initialMovements);
  const [sales, setSales] = useState(initialSales);
  const [suppliers, setSuppliers] = useState(initialSuppliers);
  const [purchases, setPurchases] = useState<Purchase[]>([]);
  const role: Role = auth?.user ? (auth.user.role === "ADMIN" ? "admin" : "operador") : localRole;
  const user = auth?.user ? auth.user.fullName : role === "admin" ? "Administrador" : "Operador";
  const rate = auth?.exchangeRate ? auth.exchangeRate.rateVesPerUsd : localRate;
  const setRole = (r: Role) => {
    if (!auth?.user) setLocalRole(r);
  };
  const setRate = (r: number) => setLocalRate(r);

  const value = useMemo<Store>(() => {
    const addMoves = (items: Omit<Movement, "id" | "date" | "user">[]) =>
      setMovements((m) => {
        let id = m.reduce((a, x) => Math.max(a, x.id), 0);
        const date = nowIso();
        return [...m, ...items.map((i) => ({ ...i, id: ++id, date, user }))];
      });
    return {
      role, setRole, user, rate, setRate, products, movements, sales, suppliers, purchases,
      upsertProduct: (np, originalSku) => setProducts((ps) => {
        const key = originalSku ?? np.sku;
        return ps.some((x) => x.sku === key) ? ps.map((x) => (x.sku === key ? np : x)) : [...ps, np];
      }),
      adjustStock: (sku, delta, reason) => {
        const prod = products.find((x) => x.sku === sku); if (!prod) return;
        const resulting = Math.max(0, prod.stock + delta);
        setProducts((ps) => ps.map((x) => (x.sku === sku ? { ...x, stock: resulting } : x)));
        addMoves([{ sku, type: "ajuste", qty: resulting - prod.stock, resulting, note: reason }]);
      },
      registerSale: (lines, payments, changeUsd) => {
        const id = sales.reduce((a, s) => Math.max(a, s.id), 1000) + 1;
        const totalUsd = +lines.reduce((a, l) => a + l.qty * l.price, 0).toFixed(2);
        const sale: Sale = { id, date: nowIso(), lines, totalUsd, rate, payments, changeUsd, user };
        setSales((s) => [...s, sale]);
        setProducts((ps) => ps.map((x) => { const l = lines.find((y) => y.sku === x.sku); return l ? { ...x, stock: x.stock - l.qty } : x; }));
        addMoves(lines.map((l) => ({ sku: l.sku, type: "venta" as const, qty: -l.qty, resulting: (products.find((x) => x.sku === l.sku)?.stock ?? 0) - l.qty, note: `Venta #${id}` })));
        return sale;
      },
      registerPurchase: (supplierId, invoice, lines, updateCosts) => {
        const id = purchases.length + 1;
        const total = +lines.reduce((a, l) => a + l.qty * l.unitCost, 0).toFixed(2);
        setPurchases((ps) => [...ps, { id, date: nowIso(), supplierId, invoice, lines, total }]);
        setProducts((ps) => ps.map((x) => { const l = lines.find((y) => y.sku === x.sku); return l ? { ...x, stock: x.stock + l.qty, cost: updateCosts ? l.unitCost : x.cost } : x; }));
        const sup = suppliers.find((s) => s.id === supplierId)?.name ?? "";
        addMoves(lines.map((l) => ({ sku: l.sku, type: "compra" as const, qty: l.qty, resulting: (products.find((x) => x.sku === l.sku)?.stock ?? 0) + l.qty, note: `Fact. ${invoice} ${sup}` })));
      },
      importProducts: (rows) => {
        const moves: Omit<Movement, "id" | "date" | "user">[] = [];
        rows.forEach((r) => { const old = products.find((x) => x.sku === r.sku); if (!old || old.stock !== r.stock) moves.push({ sku: r.sku, type: "importación", qty: r.stock - (old?.stock ?? 0), resulting: r.stock, note: old ? "Actualización por Excel" : "Producto nuevo por Excel" }); });
        setProducts((ps) => { const next = ps.map((x) => rows.find((r) => r.sku === x.sku) ?? x); rows.forEach((r) => { if (!ps.some((x) => x.sku === r.sku)) next.push(r); }); return next; });
        addMoves(moves);
      },
      addSupplier: (s) => setSuppliers((ss) => [...ss, { ...s, id: ss.reduce((a, x) => Math.max(a, x.id), 0) + 1 }]),
    };
  }, [role, user, rate, products, movements, sales, suppliers, purchases]);

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useStore() {
  const s = useContext(Ctx);
  if (!s) throw new Error("useStore fuera de StoreProvider");
  return s;
}
