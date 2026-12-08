type StockBadgeProps = {
  currentStock: number;
  minimumStock: number;
  unitAbbreviation: string;
};

function formatStockQty(value: number): string {
  if (!Number.isFinite(value)) return "0";
  return Number(value.toFixed(4)).toLocaleString("en-US", {
    maximumFractionDigits: 4,
  });
}

export function StockBadge({
  currentStock,
  minimumStock,
  unitAbbreviation,
}: StockBadgeProps) {
  const outOfStock = currentStock <= 0;
  const low = !outOfStock && currentStock <= minimumStock;

  const textClass = outOfStock
    ? "font-semibold text-red-600 dark:text-red-400"
    : low
      ? "font-semibold text-amber-700 dark:text-amber-300"
      : "text-foreground";

  const dotClass = outOfStock
    ? "bg-red-600"
    : low
      ? "bg-amber-500"
      : "bg-emerald-600";

  return (
    <span className={`inline-flex items-center gap-1.5 tabular-nums ${textClass}`}>
      <span className={`size-2 rounded-full ${dotClass}`} />
      {formatStockQty(currentStock)} {unitAbbreviation}
    </span>
  );
}
