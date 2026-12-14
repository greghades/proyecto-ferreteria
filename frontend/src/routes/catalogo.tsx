import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { createFileRoute } from "@tanstack/react-router";
import { AlertTriangle, Plus, Power, Search, SlidersHorizontal, Tag, Trash2 } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { toast } from "sonner";

import { PageHeader, meta } from "@/components/app/AppShell";
import { StockBadge } from "@/components/app/StockBadge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { useAuth } from "@/lib/auth";
import { fmtUsd, fmtVes } from "@/lib/store";
import {
  addProductUnit,
  createCategory,
  createProduct,
  createUnit,
  deleteProductUnit,
  fetchCategories,
  fetchProducts,
  fetchUnits,
  updateCategory,
  updateProduct,
  updateProductStatus,
  updateUnit,
  type CategoryDto,
  type ProductDto,
  type ProductPayload,
  type UnitDto,
} from "@/services/api";

export const Route = createFileRoute("/catalogo")({
  head: () => meta("Catálogo y precios", "Buscador rápido de mostrador, precios USD/VES y gestión de catálogo."),
  component: Catalogo,
});

function fmtCostUsd(value: number | null): string {
  if (value === null || value === undefined) return "—";
  return `$${value.toLocaleString("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 6,
  })}`;
}

function calculateAutoSalePrice(cost: number, markupPct: number): number {
  if (!(cost > 0)) return 0;
  return Number((cost * (1 + markupPct / 100)).toFixed(4));
}

function calculateEffectiveMarkup(cost: number, salePrice: number): number | null {
  if (!(cost > 0) || !(salePrice > 0)) return null;
  return Number((((salePrice - cost) / cost) * 100).toFixed(4));
}

function Catalogo() {
  const { user, exchangeRate, syncBcvAuto } = useAuth();
  const isAdmin = user?.role === "ADMIN";
  const queryClient = useQueryClient();

  useEffect(() => {
    void syncBcvAuto();
  }, [syncBcvAuto]);

  const [q, setQ] = useState("");
  const [selectedCategoryId, setSelectedCategoryId] = useState<number | null>(null);
  const [onlyPricePending, setOnlyPricePending] = useState(false);
  const [onlyLowStock, setOnlyLowStock] = useState(false);
  const [includeInactive, setIncludeInactive] = useState(false);

  const [editingProduct, setEditingProduct] = useState<{ product: ProductDto | null; isNew: boolean } | null>(null);
  const [mastersOpen, setMastersOpen] = useState(false);

  const categoriesQuery = useQuery({
    queryKey: ["catalog-categories"],
    queryFn: fetchCategories,
  });

  const unitsQuery = useQuery({
    queryKey: ["catalog-units"],
    queryFn: fetchUnits,
  });

  const productsQuery = useQuery({
    queryKey: [
      "catalog-products",
      {
        q: q.trim(),
        categoryId: selectedCategoryId,
        pricePending: onlyPricePending ? true : null,
        lowStock: onlyLowStock ? true : null,
        includeInactive: isAdmin ? includeInactive : false,
        rateId: exchangeRate?.id ?? null,
      },
    ],
    queryFn: () =>
      fetchProducts({
        q: q.trim(),
        categoryId: selectedCategoryId,
        pricePending: onlyPricePending ? true : null,
        lowStock: onlyLowStock ? true : null,
        includeInactive: isAdmin ? includeInactive : false,
      }),
  });

  const toggleStatusMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => updateProductStatus(id, active),
    onSuccess: (updated) => {
      toast.success(updated.active ? "Producto activado" : "Producto desactivado");
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo cambiar el estado del producto");
    },
  });

  const categories = categoriesQuery.data ?? [];
  const units = unitsQuery.data ?? [];
  const products = productsQuery.data ?? [];
  const currentRate = exchangeRate?.rateVesPerUsd ?? 0;

  return (
    <>
      <PageHeader
        title="Catálogo y consulta de precios"
        subtitle={`${products.length} producto${products.length === 1 ? "" : "s"} encontrados`}
      >
        {isAdmin && (
          <div className="flex flex-wrap items-center gap-2">
            <Button variant="outline" onClick={() => setMastersOpen(true)}>
              <SlidersHorizontal className="size-4" />
              Categorías / Unidades
            </Button>
            <Button onClick={() => setEditingProduct({ product: null, isNew: true })}>
              <Plus className="size-4" />
              Nuevo producto
            </Button>
          </div>
        )}
      </PageHeader>

      <div className="mb-4 flex flex-col gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <div className="relative min-w-64 flex-1">
            <Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              autoFocus
              className="pl-9"
              placeholder="Buscar por código o nombre…"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              aria-label="Buscar productos"
            />
          </div>
          <Button
            size="sm"
            variant={onlyPricePending ? "default" : "outline"}
            onClick={() => setOnlyPricePending((prev) => !prev)}
          >
            <Tag className="size-3.5" />
            Precio pendiente
          </Button>
          <Button
            size="sm"
            variant={onlyLowStock ? "default" : "outline"}
            onClick={() => setOnlyLowStock((prev) => !prev)}
          >
            <AlertTriangle className="size-3.5" />
            Stock bajo
          </Button>
          {isAdmin && (
            <Button
              size="sm"
              variant={includeInactive ? "secondary" : "outline"}
              onClick={() => setIncludeInactive((prev) => !prev)}
            >
              Incluir inactivos
            </Button>
          )}
        </div>

        <div className="flex flex-wrap gap-1.5">
          <Button
            size="sm"
            variant={selectedCategoryId === null ? "default" : "outline"}
            onClick={() => setSelectedCategoryId(null)}
          >
            Todas
          </Button>
          {categories.map((cat) => (
            <Button
              key={cat.id}
              size="sm"
              variant={selectedCategoryId === cat.id ? "default" : "outline"}
              onClick={() => setSelectedCategoryId(cat.id)}
            >
              {cat.name}
            </Button>
          ))}
        </div>
      </div>

      <Card className="p-0">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Código</TableHead>
              <TableHead>Nombre</TableHead>
              <TableHead>Categoría</TableHead>
              <TableHead>Unidad</TableHead>
              <TableHead>Existencia</TableHead>
              {isAdmin && <TableHead className="text-right">Costo USD</TableHead>}
              {isAdmin && <TableHead className="text-right">Margen %</TableHead>}
              <TableHead className="text-right">Precio USD</TableHead>
              <TableHead className="text-right">Oferta USD</TableHead>
              <TableHead className="text-right">Precio VES</TableHead>
              {isAdmin && <TableHead className="text-right">Acciones</TableHead>}
            </TableRow>
          </TableHeader>
          <TableBody>
            {productsQuery.isLoading && (
              <TableRow>
                <TableCell colSpan={isAdmin ? 11 : 8} className="py-10 text-center text-muted-foreground">
                  Cargando catálogo…
                </TableCell>
              </TableRow>
            )}
            {!productsQuery.isLoading &&
              products.map((p) => {
                const displayUsd = p.salePrice;
                const displayVes =
                  p.salePriceVes !== null
                    ? p.salePriceVes
                    : currentRate > 0
                      ? p.salePrice * currentRate
                      : 0;
                const hasCustomEffectiveMarkup =
                  p.effectiveMarkupPct !== null &&
                  p.markupPct !== null &&
                  Math.abs(p.effectiveMarkupPct - p.markupPct) > 0.01;

                return (
                  <TableRow key={p.id} className={!p.active ? "opacity-60" : undefined}>
                    <TableCell className="font-mono text-xs">{p.code}</TableCell>
                    <TableCell>
                      <div className="flex flex-wrap items-center gap-1.5 font-medium">
                        <span>{p.name}</span>
                        {p.pricePending && (
                          <Badge className="bg-amber-500/15 text-amber-700 border-amber-500/30 dark:text-amber-300">
                            Precio pendiente
                          </Badge>
                        )}
                        {p.offerPriceUsd !== null && (
                          <Badge className="bg-emerald-500/15 text-emerald-700 border-emerald-500/30 dark:text-emerald-300">
                            Oferta $
                          </Badge>
                        )}
                        {!p.active && <Badge variant="secondary">Inactivo</Badge>}
                      </div>
                      {p.units.length > 0 && (
                        <p className="mt-0.5 text-xs text-muted-foreground">
                          Presentaciones:{" "}
                          {p.units
                            .map(
                              (u) =>
                                `${u.unitAbbreviation} (×${u.conversionFactorToBase} ${p.baseUnitAbbreviation})`,
                            )
                            .join(", ")}
                        </p>
                      )}
                    </TableCell>
                    <TableCell className="text-muted-foreground">{p.categoryName}</TableCell>
                    <TableCell className="text-muted-foreground">{p.baseUnitAbbreviation}</TableCell>
                    <TableCell>
                      <StockBadge
                        currentStock={p.currentStock}
                        minimumStock={p.minimumStock}
                        unitAbbreviation={p.baseUnitAbbreviation}
                      />
                    </TableCell>
                    {isAdmin && (
                      <TableCell className="text-right tabular-nums text-muted-foreground">
                        {fmtCostUsd(p.referenceUnitCostBaseUsd)}
                      </TableCell>
                    )}
                    {isAdmin && (
                      <TableCell className="text-right tabular-nums text-muted-foreground">
                        <span>{p.markupPct !== null ? `${p.markupPct.toFixed(2)}%` : "—"}</span>
                        {hasCustomEffectiveMarkup && p.effectiveMarkupPct !== null && (
                          <span className="block text-[11px] text-amber-600 dark:text-amber-400">
                            Efec: {p.effectiveMarkupPct.toFixed(2)}%
                          </span>
                        )}
                      </TableCell>
                    )}
                    <TableCell className="text-right tabular-nums font-medium">
                      {p.pricePending ? (
                        <span className="text-xs text-muted-foreground">Por definir</span>
                      ) : (
                        fmtUsd(displayUsd)
                      )}
                    </TableCell>
                    <TableCell className="text-right tabular-nums">
                      {p.offerPriceUsd !== null ? (
                        <span className="font-semibold text-emerald-700 dark:text-emerald-300">
                          {fmtUsd(p.offerPriceUsd)}
                        </span>
                      ) : (
                        <span className="text-muted-foreground">—</span>
                      )}
                    </TableCell>
                    <TableCell className="text-right tabular-nums">
                      {p.pricePending ? "—" : fmtVes(displayVes)}
                    </TableCell>
                    {isAdmin && (
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1">
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() => setEditingProduct({ product: p, isNew: false })}
                          >
                            Editar
                          </Button>
                          <Button
                            size="sm"
                            variant="ghost"
                            title={p.active ? "Desactivar producto" : "Activar producto"}
                            aria-label={p.active ? `Desactivar ${p.name}` : `Activar ${p.name}`}
                            disabled={toggleStatusMutation.isPending}
                            onClick={() =>
                              toggleStatusMutation.mutate({ id: p.id, active: !p.active })
                            }
                          >
                            <Power className="size-3.5" />
                          </Button>
                        </div>
                      </TableCell>
                    )}
                  </TableRow>
                );
              })}
            {!productsQuery.isLoading && products.length === 0 && (
              <TableRow>
                <TableCell colSpan={isAdmin ? 11 : 8} className="py-10 text-center text-muted-foreground">
                  {q.trim()
                    ? `Sin resultados para “${q.trim()}”`
                    : "No hay productos que coincidan con los filtros seleccionados."}
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </Card>

      {isAdmin && editingProduct && (
        <ProductDialog
          key={editingProduct.product?.id ?? "new"}
          initial={editingProduct.product}
          isNew={editingProduct.isNew}
          categories={categories}
          units={units}
          currentRate={currentRate}
          onClose={() => setEditingProduct(null)}
          onSaved={(saved) => setEditingProduct({ product: saved, isNew: false })}
        />
      )}

      {isAdmin && mastersOpen && (
        <MasterDataDialog
          categories={categories}
          units={units}
          onClose={() => setMastersOpen(false)}
        />
      )}
    </>
  );
}

type ProductDialogProps = {
  initial: ProductDto | null;
  isNew: boolean;
  categories: CategoryDto[];
  units: UnitDto[];
  currentRate: number;
  onClose: () => void;
  onSaved: (saved: ProductDto) => void;
};

function ProductDialog({
  initial,
  isNew,
  categories,
  units,
  currentRate,
  onClose,
  onSaved,
}: ProductDialogProps) {
  const queryClient = useQueryClient();

  const defaultCategoryId = initial?.categoryId ?? categories[0]?.id ?? 0;
  const defaultUnitId = initial?.baseUnitId ?? units[0]?.id ?? 0;

  const [code, setCode] = useState(initial?.code ?? "");
  const [name, setName] = useState(initial?.name ?? "");
  const [categoryId, setCategoryId] = useState<number>(defaultCategoryId);
  const [baseUnitId, setBaseUnitId] = useState<number>(defaultUnitId);
  const [costStr, setCostStr] = useState(
    initial?.referenceUnitCostBaseUsd !== null && initial?.referenceUnitCostBaseUsd !== undefined
      ? String(initial.referenceUnitCostBaseUsd)
      : "0",
  );
  const [markupStr, setMarkupStr] = useState(
    initial?.markupPct !== null && initial?.markupPct !== undefined
      ? String(initial.markupPct)
      : "40",
  );
  const [manualSalePrice, setManualSalePrice] = useState<string | null>(() => {
    if (!initial) return null;
    const auto = calculateAutoSalePrice(
      initial.referenceUnitCostBaseUsd ?? 0,
      initial.markupPct ?? 40,
    );
    return Math.abs(initial.salePrice - auto) > 0.0001 ? String(initial.salePrice) : null;
  });
  const [hasOffer, setHasOffer] = useState(initial?.offerPriceUsd !== null && initial?.offerPriceUsd !== undefined);
  const [offerStr, setOfferStr] = useState(
    initial?.offerPriceUsd !== null && initial?.offerPriceUsd !== undefined
      ? String(initial.offerPriceUsd)
      : "",
  );
  const [minStockStr, setMinStockStr] = useState(
    initial ? String(initial.minimumStock) : "0",
  );

  // Estado para agregar presentaciones (product_units)
  const [newUnitId, setNewUnitId] = useState<number>(0);
  const [newFactorStr, setNewFactorStr] = useState("1");
  const [newCanPurchase, setNewCanPurchase] = useState(true);
  const [newCanSell, setNewCanSell] = useState(true);
  const [newAllowsFraction, setNewAllowsFraction] = useState(false);

  const productUnits = initial?.units ?? [];

  const availablePresentationUnits = useMemo(() => {
    const usedIds = new Set<number>([baseUnitId, ...productUnits.map((u) => u.unitId)]);
    return units.filter((u) => !usedIds.has(u.id));
  }, [units, baseUnitId, productUnits]);

  const selectedBaseUnit = useMemo(
    () => units.find((u) => u.id === baseUnitId),
    [units, baseUnitId],
  );
  const baseAllowsFraction = selectedBaseUnit?.allowsFraction ?? false;

  const selectedPresentationUnit = useMemo(
    () => availablePresentationUnits.find((u) => u.id === newUnitId),
    [availablePresentationUnits, newUnitId],
  );
  const presentationUnitAllowsFraction = selectedPresentationUnit?.allowsFraction ?? false;

  useEffect(() => {
    const first = availablePresentationUnits[0];
    if (first) {
      setNewUnitId(first.id);
      setNewAllowsFraction(first.allowsFraction);
    } else {
      setNewUnitId(0);
      setNewAllowsFraction(false);
    }
  }, [availablePresentationUnits]);

  const parsedCost = Number(costStr) || 0;
  const parsedMarkup = Number(markupStr) || 0;
  const autoSalePrice = calculateAutoSalePrice(parsedCost, parsedMarkup);
  const effectiveSalePrice =
    manualSalePrice !== null ? Number(manualSalePrice) || 0 : autoSalePrice;
  const effectiveMarkup = calculateEffectiveMarkup(parsedCost, effectiveSalePrice);
  const parsedOffer = hasOffer && offerStr.trim() ? Number(offerStr) : null;
  const finalUsd = parsedOffer !== null && parsedOffer > 0 ? parsedOffer : effectiveSalePrice;

  const saveMutation = useMutation({
    mutationFn: (payload: ProductPayload) =>
      isNew || !initial ? createProduct(payload) : updateProduct(initial.id, payload),
    onSuccess: (saved) => {
      toast.success(isNew ? "Producto creado" : "Producto actualizado");
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
      if (isNew) {
        onClose();
      } else {
        onSaved(saved);
      }
    },
    onError: (err: Error) => {
      toast.error(err.message || "Error al guardar producto");
    },
  });

  const addUnitMutation = useMutation({
    mutationFn: () =>
      addProductUnit(initial!.id, {
        unitId: newUnitId,
        conversionFactorToBase: Number(newFactorStr),
        canPurchase: newCanPurchase,
        canSell: newCanSell,
        allowsFraction: newAllowsFraction,
      }),
    onSuccess: (updated) => {
      toast.success("Presentación agregada");
      setNewFactorStr("1");
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
      onSaved(updated);
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo agregar la presentación");
    },
  });

  const deleteUnitMutation = useMutation({
    mutationFn: (productUnitId: number) => deleteProductUnit(initial!.id, productUnitId),
    onSuccess: () => {
      toast.success("Presentación eliminada");
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
      if (initial) {
        onSaved({
          ...initial,
          units: initial.units.filter((u) => !deleteUnitMutation.variables || u.id !== deleteUnitMutation.variables),
        });
      }
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo eliminar la presentación");
    },
  });

  const handleSave = () => {
    if (!name.trim()) {
      toast.error("El nombre del producto es obligatorio");
      return;
    }
    if (!categoryId || !baseUnitId) {
      toast.error("Categoría y unidad base son obligatorias");
      return;
    }
    if (parsedCost < 0 || parsedMarkup < 0 || effectiveSalePrice < 0) {
      toast.error("Los montos y porcentajes no pueden ser negativos");
      return;
    }
    if (hasOffer && (!parsedOffer || parsedOffer <= 0)) {
      toast.error("El precio de oferta en divisas debe ser mayor que cero");
      return;
    }

    const parsedMinStock = Number(minStockStr || 0);
    if (Number.isNaN(parsedMinStock) || parsedMinStock < 0) {
      toast.error("El stock mínimo no puede ser negativo");
      return;
    }
    if (!baseAllowsFraction && !Number.isInteger(parsedMinStock)) {
      toast.error(
        `La unidad "${selectedBaseUnit?.name ?? "base"}" solo permite stock mínimo en números enteros`,
      );
      return;
    }

    const payload: ProductPayload = {
      categoryId,
      baseUnitId,
      code: code.trim() ? code.trim().toUpperCase() : null,
      name: name.trim(),
      referenceUnitCostBaseUsd: parsedCost,
      markupPct: parsedMarkup,
      salePrice: manualSalePrice !== null ? effectiveSalePrice : null,
      offerPriceUsd: parsedOffer,
      minimumStock: parsedMinStock,
    };
    saveMutation.mutate(payload);
  };

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90vh] max-w-2xl overflow-y-auto">
        <DialogHeader>
          <DialogTitle>{isNew ? "Nuevo producto" : `Editar ${initial?.code}`}</DialogTitle>
        </DialogHeader>

        <div className="grid grid-cols-2 gap-3 text-sm">
          <Field label="Código (opcional)">
            <Input
              value={code}
              onChange={(e) => setCode(e.target.value.toUpperCase())}
              placeholder="Dejar vacío para autogenerar INT-XXXX"
              aria-label="Código del producto"
            />
          </Field>

          <Field label="Categoría">
            <select
              className="h-9 w-full rounded-md border border-input bg-background px-3 text-sm"
              value={categoryId}
              onChange={(e) => setCategoryId(Number(e.target.value))}
              aria-label="Categoría"
            >
              {categories.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </Field>

          <Field label="Nombre del producto" wide>
            <Input
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ej: Cable THW #12"
              aria-label="Nombre del producto"
            />
          </Field>

          <Field label="Unidad base">
            <select
              className="h-9 w-full rounded-md border border-input bg-background px-3 text-sm"
              value={baseUnitId}
              onChange={(e) => setBaseUnitId(Number(e.target.value))}
              aria-label="Unidad base"
            >
              {units.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.name} ({u.abbreviation})
                </option>
              ))}
            </select>
          </Field>

          <Field
            label={`Stock mínimo (${baseAllowsFraction ? "permite decimales" : "solo enteros"})`}
          >
            <Input
              type="number"
              step={baseAllowsFraction ? "0.01" : "1"}
              min="0"
              value={minStockStr}
              onChange={(e) => setMinStockStr(e.target.value)}
              aria-label="Stock mínimo"
            />
          </Field>

          <Field label="Costo unitario base (USD, hasta 6 dec)">
            <Input
              type="number"
              step="0.000001"
              min="0"
              value={costStr}
              onChange={(e) => setCostStr(e.target.value)}
              aria-label="Costo base USD"
            />
          </Field>

          <Field label="Margen de utilidad (%)">
            <Input
              type="number"
              step="0.01"
              min="0"
              value={markupStr}
              onChange={(e) => setMarkupStr(e.target.value)}
              aria-label="Margen %"
            />
          </Field>

          <Field label="Precio de venta USD (calculado o manual)" wide>
            <div className="flex items-center gap-2">
              <Input
                type="number"
                step="0.0001"
                min="0"
                value={manualSalePrice !== null ? manualSalePrice : String(autoSalePrice)}
                onChange={(e) => setManualSalePrice(e.target.value)}
                aria-label="Precio de venta USD"
              />
              {manualSalePrice !== null && (
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={() => setManualSalePrice(null)}
                >
                  Usar calculado
                </Button>
              )}
            </div>
            {manualSalePrice !== null && effectiveMarkup !== null && (
              <p className="text-xs text-amber-600 dark:text-amber-400">
                Precio manual activo · Margen efectivo: {effectiveMarkup.toFixed(2)}% (no
                sobrescribe tu margen configurado del {parsedMarkup.toFixed(2)}%)
              </p>
            )}
          </Field>

          <Field label="Precio oferta en divisas (USD)" wide>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={hasOffer}
                onChange={(e) => setHasOffer(e.target.checked)}
                id="offer-usd-toggle"
                className="size-4 accent-primary"
              />
              <label htmlFor="offer-usd-toggle" className="text-xs">
                Activar Oferta $
              </label>
              {hasOffer && (
                <Input
                  type="number"
                  step="0.0001"
                  min="0.0001"
                  className="w-36"
                  value={offerStr}
                  onChange={(e) => setOfferStr(e.target.value)}
                  aria-label="Precio de oferta USD"
                />
              )}
            </div>
            <p className="mt-1 text-[11px] text-muted-foreground">
              Aplica únicamente cuando el cliente paga el 100% en divisas (USD). No modifica el precio en Bs.
            </p>
          </Field>
        </div>

        <div className="grid grid-cols-3 gap-3 rounded-md bg-secondary p-3 text-sm">
          <div>
            <p className="text-xs text-muted-foreground">Precio calculado (margen)</p>
            <p className="font-medium tabular-nums">{fmtUsd(autoSalePrice)}</p>
          </div>
          <div>
            <p className="text-xs text-muted-foreground">Precio final USD</p>
            <p className="font-semibold tabular-nums">
              {finalUsd === 0 ? "Precio pendiente" : fmtUsd(finalUsd)}
            </p>
          </div>
          <div>
            <p className="text-xs text-muted-foreground">Precio final VES</p>
            <p className="font-semibold tabular-nums">
              {finalUsd === 0 || currentRate <= 0 ? "—" : fmtVes(finalUsd * currentRate)}
            </p>
          </div>
        </div>

        {!isNew && initial && (
          <div className="space-y-3 border-t pt-3">
            <div>
              <h3 className="text-sm font-semibold">Presentaciones (product_units)</h3>
              <p className="text-xs text-muted-foreground">
                Conversiones hacia la unidad base ({initial.baseUnitAbbreviation}).
              </p>
            </div>

            {productUnits.length > 0 ? (
              <div className="space-y-1.5">
                {productUnits.map((pu) => (
                  <div
                    key={pu.id}
                    className="flex items-center justify-between rounded-md border px-3 py-1.5 text-xs"
                  >
                    <div>
                      <span className="font-medium">
                        {pu.unitName} ({pu.unitAbbreviation})
                      </span>{" "}
                      = <span className="font-mono">{pu.conversionFactorToBase}</span>{" "}
                      {initial.baseUnitAbbreviation}
                      <span className="ml-2 text-muted-foreground">
                        {[
                          pu.canPurchase ? "Compra" : null,
                          pu.canSell ? "Venta" : null,
                          pu.allowsFraction ? "Fraccionable" : null,
                        ]
                          .filter(Boolean)
                          .join(" · ")}
                      </span>
                    </div>
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      disabled={deleteUnitMutation.isPending}
                      onClick={() => deleteUnitMutation.mutate(pu.id)}
                      aria-label={`Eliminar presentación ${pu.unitName}`}
                    >
                      <Trash2 className="size-3.5 text-destructive" />
                    </Button>
                  </div>
                ))}
              </div>
            ) : (
              <p className="text-xs text-muted-foreground">Sin presentaciones adicionales configuradas.</p>
            )}

            {availablePresentationUnits.length > 0 && (
              <div className="space-y-2 rounded-md bg-muted/40 p-2.5 text-xs">
                <div className="grid grid-cols-12 items-end gap-2">
                  <div className="col-span-4 space-y-1">
                    <span className="font-medium text-muted-foreground">Unidad</span>
                    <select
                      aria-label="Unidad de presentación"
                      className="h-8 w-full rounded-md border border-input bg-background px-2 text-xs"
                      value={newUnitId}
                      onChange={(e) => {
                        const uid = Number(e.target.value);
                        setNewUnitId(uid);
                        const found = availablePresentationUnits.find((u) => u.id === uid);
                        setNewAllowsFraction(found ? found.allowsFraction : false);
                      }}
                    >
                      {availablePresentationUnits.map((u) => (
                        <option key={u.id} value={u.id}>
                          {u.name} ({u.abbreviation})
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="col-span-3 space-y-1">
                    <span className="font-medium text-muted-foreground">Factor a base</span>
                    <Input
                      type="number"
                      step="0.0001"
                      min="0.0001"
                      className="h-8 text-xs"
                      value={newFactorStr}
                      onChange={(e) => setNewFactorStr(e.target.value)}
                    />
                  </div>
                  <div className="col-span-3 flex flex-col gap-1">
                    <label className="flex items-center gap-1.5">
                      <input
                        type="checkbox"
                        checked={newCanPurchase}
                        onChange={(e) => setNewCanPurchase(e.target.checked)}
                      />
                      Compra
                    </label>
                    <label className="flex items-center gap-1.5">
                      <input
                        type="checkbox"
                        checked={newCanSell}
                        onChange={(e) => setNewCanSell(e.target.checked)}
                      />
                      Venta
                    </label>
                  </div>
                  <div className="col-span-2">
                    <Button
                      type="button"
                      size="sm"
                      className="w-full"
                      disabled={addUnitMutation.isPending || !newUnitId || Number(newFactorStr) <= 0}
                      onClick={() => addUnitMutation.mutate()}
                    >
                      Agregar
                    </Button>
                  </div>
                </div>
                <div className="flex items-center gap-2 pt-1">
                  <label className="flex items-center gap-1.5">
                    <input
                      type="checkbox"
                      aria-label="Permite decimales en presentación"
                      checked={presentationUnitAllowsFraction ? newAllowsFraction : false}
                      disabled={!presentationUnitAllowsFraction}
                      onChange={(e) =>
                        setNewAllowsFraction(presentationUnitAllowsFraction && e.target.checked)
                      }
                    />
                    Permite decimales
                  </label>
                  {!presentationUnitAllowsFraction && selectedPresentationUnit && (
                    <span className="text-[11px] text-muted-foreground">
                      Solo enteros (según unidad {selectedPresentationUnit.abbreviation})
                    </span>
                  )}
                </div>
              </div>
            )}
          </div>
        )}

        <DialogFooter>
          <Button variant="outline" onClick={onClose}>
            Cancelar
          </Button>
          <Button disabled={saveMutation.isPending} onClick={handleSave}>
            {saveMutation.isPending ? "Guardando…" : "Guardar"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function MasterDataDialog({
  categories,
  units,
  onClose,
}: {
  categories: CategoryDto[];
  units: UnitDto[];
  onClose: () => void;
}) {
  const queryClient = useQueryClient();

  const [catName, setCatName] = useState("");
  const [catDesc, setCatDesc] = useState("");
  const [editingCatId, setEditingCatId] = useState<number | null>(null);

  const [unitName, setUnitName] = useState("");
  const [unitAbbr, setUnitAbbr] = useState("");
  const [unitFraction, setUnitFraction] = useState(false);
  const [editingUnitId, setEditingUnitId] = useState<number | null>(null);

  const catMutation = useMutation({
    mutationFn: () =>
      editingCatId
        ? updateCategory(editingCatId, { name: catName.trim(), description: catDesc.trim() || null })
        : createCategory({ name: catName.trim(), description: catDesc.trim() || null }),
    onSuccess: () => {
      toast.success(editingCatId ? "Categoría actualizada" : "Categoría creada");
      setCatName("");
      setCatDesc("");
      setEditingCatId(null);
      void queryClient.invalidateQueries({ queryKey: ["catalog-categories"] });
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
    },
    onError: (err: Error) => toast.error(err.message || "Error al guardar categoría"),
  });

  const unitMutation = useMutation({
    mutationFn: () =>
      editingUnitId
        ? updateUnit(editingUnitId, {
            name: unitName.trim(),
            abbreviation: unitAbbr.trim(),
            allowsFraction: unitFraction,
          })
        : createUnit({
            name: unitName.trim(),
            abbreviation: unitAbbr.trim(),
            allowsFraction: unitFraction,
          }),
    onSuccess: () => {
      toast.success(editingUnitId ? "Unidad actualizada" : "Unidad creada");
      setUnitName("");
      setUnitAbbr("");
      setUnitFraction(false);
      setEditingUnitId(null);
      void queryClient.invalidateQueries({ queryKey: ["catalog-units"] });
      void queryClient.invalidateQueries({ queryKey: ["catalog-products"] });
    },
    onError: (err: Error) => toast.error(err.message || "Error al guardar unidad"),
  });

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90vh] max-w-2xl overflow-y-auto">
        <DialogHeader>
          <DialogTitle>Gestión de Categorías y Unidades</DialogTitle>
        </DialogHeader>

        <div className="grid gap-6 md:grid-cols-2">
          <div className="space-y-3">
            <h3 className="text-sm font-semibold">Categorías</h3>
            <div className="space-y-2 rounded-md border p-3 text-xs">
              <Input
                placeholder="Nombre de categoría"
                value={catName}
                onChange={(e) => setCatName(e.target.value)}
              />
              <Input
                placeholder="Descripción (opcional)"
                value={catDesc}
                onChange={(e) => setCatDesc(e.target.value)}
              />
              <div className="flex gap-2">
                <Button
                  size="sm"
                  disabled={!catName.trim() || catMutation.isPending}
                  onClick={() => catMutation.mutate()}
                >
                  {editingCatId ? "Actualizar" : "Crear categoría"}
                </Button>
                {editingCatId && (
                  <Button
                    size="sm"
                    variant="ghost"
                    onClick={() => {
                      setEditingCatId(null);
                      setCatName("");
                      setCatDesc("");
                    }}
                  >
                    Cancelar
                  </Button>
                )}
              </div>
            </div>
            <div className="max-h-48 space-y-1 overflow-y-auto text-xs">
              {categories.map((c) => (
                <div
                  key={c.id}
                  className="flex items-center justify-between rounded border px-2.5 py-1.5"
                >
                  <span>{c.name}</span>
                  <Button
                    size="sm"
                    variant="ghost"
                    className="h-6 px-2 text-xs"
                    onClick={() => {
                      setEditingCatId(c.id);
                      setCatName(c.name);
                      setCatDesc(c.description ?? "");
                    }}
                  >
                    Editar
                  </Button>
                </div>
              ))}
            </div>
          </div>

          <div className="space-y-3">
            <h3 className="text-sm font-semibold">Unidades de medida</h3>
            <div className="space-y-2 rounded-md border p-3 text-xs">
              <Input
                placeholder="Nombre (ej. Litro)"
                value={unitName}
                onChange={(e) => setUnitName(e.target.value)}
              />
              <Input
                placeholder="Abreviatura (ej. L)"
                value={unitAbbr}
                onChange={(e) => setUnitAbbr(e.target.value)}
              />
              <label className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={unitFraction}
                  onChange={(e) => setUnitFraction(e.target.checked)}
                />
                Permite decimales / fracción
              </label>
              <div className="flex gap-2">
                <Button
                  size="sm"
                  disabled={!unitName.trim() || !unitAbbr.trim() || unitMutation.isPending}
                  onClick={() => unitMutation.mutate()}
                >
                  {editingUnitId ? "Actualizar" : "Crear unidad"}
                </Button>
                {editingUnitId && (
                  <Button
                    size="sm"
                    variant="ghost"
                    onClick={() => {
                      setEditingUnitId(null);
                      setUnitName("");
                      setUnitAbbr("");
                      setUnitFraction(false);
                    }}
                  >
                    Cancelar
                  </Button>
                )}
              </div>
            </div>
            <div className="max-h-48 space-y-1 overflow-y-auto text-xs">
              {units.map((u) => (
                <div
                  key={u.id}
                  className="flex items-center justify-between rounded border px-2.5 py-1.5"
                >
                  <div className="flex items-center gap-2">
                    <span>
                      {u.name} ({u.abbreviation})
                    </span>
                    <Badge variant={u.allowsFraction ? "secondary" : "outline"} className="text-[10px]">
                      {u.allowsFraction ? "Permite decimales" : "Solo enteros"}
                    </Badge>
                  </div>
                  <Button
                    size="sm"
                    variant="ghost"
                    className="h-6 px-2 text-xs"
                    onClick={() => {
                      setEditingUnitId(u.id);
                      setUnitName(u.name);
                      setUnitAbbr(u.abbreviation);
                      setUnitFraction(u.allowsFraction);
                    }}
                  >
                    Editar
                  </Button>
                </div>
              ))}
            </div>
          </div>
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={onClose}>
            Cerrar
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function Field({
  label,
  wide,
  children,
}: {
  label: string;
  wide?: boolean;
  children: React.ReactNode;
}) {
  return (
    <div className={wide ? "col-span-2 space-y-1" : "space-y-1"}>
      <p className="text-xs font-medium text-muted-foreground">{label}</p>
      {children}
    </div>
  );
}
