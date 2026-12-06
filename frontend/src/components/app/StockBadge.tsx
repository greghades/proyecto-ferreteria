import type { Product } from "@/lib/store";
export function StockBadge({ p }: { p: Product }) {
  const low = p.stock <= p.minStock;
  return (
    <span className={`inline-flex items-center gap-1.5 tabular-nums ${low ? "font-semibold text-destructive" : ""}`}>
      <span className={`size-2 rounded-full ${p.stock === 0 ? "bg-destructive" : low ? "bg-warning" : "bg-success"}`} />
      {p.stock} {p.unit}
    </span>
  );
}
