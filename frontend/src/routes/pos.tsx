import { createFileRoute } from "@tanstack/react-router";
import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Trash2, Plus, Minus, Receipt, Ban, Tag, UserPlus } from "lucide-react";
import { toast } from "sonner";
import { PageHeader, meta } from "@/components/app/AppShell";
import { SaleReceiptDialog } from "@/components/app/SaleReceiptDialog";
import { CancelSaleDialog } from "@/components/app/CancelSaleDialog";
import { useAuth } from "@/lib/auth";
import { isUsdOfferEligible, paymentSummary, resolveCartLinePricing } from "@/lib/payments";
import { fmtDate, fmtUsd, fmtVes } from "@/lib/store";
import {
  createCustomer,
  createSale,
  fetchCustomers,
  fetchPaymentMethods,
  fetchProducts,
  fetchSaleDetail,
  fetchSales,
  type PaymentMethodDto,
  type ProductDto,
  type SaleDetailDto,
  type SaleSummaryDto,
} from "@/services/api";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

export const Route = createFileRoute("/pos")({
  head: () => meta("Punto de venta", "Ventas al contado con pago mixto en USD y VES."),
  component: Pos,
});

type CartLine = {
  product: ProductDto;
  productUnitId: number | null;
  quantity: number;
  quantityInput: string;
  negotiatedUnitPriceUsd: number | null;
};

type AddedPayment = {
  paymentMethodId: number;
  paymentMethodName: string;
  currency: "USD" | "VES";
  amount: number;
  reference: string | null;
};

function getLineUnitInfo(product: ProductDto, productUnitId: number | null) {
  if (productUnitId === null) {
    return {
      conversionFactor: 1,
      allowsFraction: product.baseUnitAllowsFraction,
      abbreviation: product.baseUnitAbbreviation,
      label: `${product.baseUnitName} (${product.baseUnitAbbreviation})`,
    };
  }
  const unit = product.units.find((u) => u.id === productUnitId);
  if (!unit) {
    return {
      conversionFactor: 1,
      allowsFraction: product.baseUnitAllowsFraction,
      abbreviation: product.baseUnitAbbreviation,
      label: `${product.baseUnitName} (${product.baseUnitAbbreviation})`,
    };
  }
  return {
    conversionFactor: unit.conversionFactorToBase,
    allowsFraction: unit.allowsFraction,
    abbreviation: unit.unitAbbreviation,
    label: `${unit.unitName} (×${unit.conversionFactorToBase} ${product.baseUnitAbbreviation})`,
  };
}

function Pos() {
  const queryClient = useQueryClient();
  const { user, exchangeRate } = useAuth();
  const isAdmin = user?.role === "ADMIN";
  const rate = exchangeRate?.rateVesPerUsd ?? 0;
  const todayStr = new Date().toISOString().slice(0, 10);

  const [q, setQ] = useState("");
  const [cart, setCart] = useState<CartLine[]>([]);
  const [paymentCondition, setPaymentCondition] = useState<"CASH" | "CREDIT">("CASH");
  const [creditCurrency, setCreditCurrency] = useState<"USD" | "VES">("USD");
  const [selectedCustomerId, setSelectedCustomerId] = useState<number | "">("");
  const [dueDate, setDueDate] = useState("");
  const [quickCustomerOpen, setQuickCustomerOpen] = useState(false);
  const [quickName, setQuickName] = useState("");
  const [quickDoc, setQuickDoc] = useState("");
  const [quickPhone, setQuickPhone] = useState("");
  const [payments, setPayments] = useState<AddedPayment[]>([]);
  const [selectedMethodId, setSelectedMethodId] = useState<number | "">("");
  const [amount, setAmount] = useState("");
  const [reference, setReference] = useState("");
  const [receipt, setReceipt] = useState<SaleDetailDto | null>(null);
  const [cancelTarget, setCancelTarget] = useState<SaleSummaryDto | null>(null);

  const { data: paymentMethods = [] } = useQuery({
    queryKey: ["payment-methods"],
    queryFn: fetchPaymentMethods,
  });

  const { data: customers = [] } = useQuery({
    queryKey: ["customers", "active"],
    queryFn: () => fetchCustomers(),
  });

  const activeMethod: PaymentMethodDto | undefined = useMemo(() => {
    if (!paymentMethods.length) return undefined;
    return paymentMethods.find((m) => m.id === selectedMethodId) ?? paymentMethods[0];
  }, [paymentMethods, selectedMethodId]);

  const term = q.trim();
  const { data: searchResults = [] } = useQuery({
    queryKey: ["products", "pos-search", term],
    queryFn: () => fetchProducts({ q: term }),
    enabled: term.length > 0,
  });

  const { data: todaySales = [] } = useQuery({
    queryKey: ["sales", "today", todayStr],
    queryFn: () => fetchSales({ date: todayStr }),
  });

  const usdOfferEligible =
    paymentCondition === "CREDIT"
      ? creditCurrency === "USD"
      : isUsdOfferEligible(payments, activeMethod?.currency ?? "USD");
  const hasAnyOfferProduct = cart.some((line) => line.product.offerPriceUsd !== null);
  const hasVesPayment =
    paymentCondition === "CREDIT"
      ? creditCurrency === "VES"
      : payments.some((p) => p.currency === "VES");

  const pricedLines = useMemo(() => {
    return cart.map((line) => {
      const unitInfo = getLineUnitInfo(line.product, line.productUnitId);
      const pricing = resolveCartLinePricing({
        salePrice: line.product.salePrice,
        offerPriceUsd: line.product.offerPriceUsd,
        conversionFactor: unitInfo.conversionFactor,
        quantity: line.quantity,
        negotiatedUnitPriceUsd: line.negotiatedUnitPriceUsd,
        usdOfferEligible,
      });
      return { line, unitInfo, pricing };
    });
  }, [cart, usdOfferEligible]);

  const totalUsd = useMemo(() => {
    return +pricedLines.reduce((acc, item) => acc + item.pricing.lineTotal, 0).toFixed(2);
  }, [pricedLines]);

  const sum = paymentSummary(totalUsd, payments, rate);

  const addProductToCart = (product: ProductDto) => {
    if (product.pricePending || product.salePrice <= 0) {
      toast.error(`"${product.name}" tiene Precio pendiente y no puede venderse`);
      return;
    }
    if (product.currentStock <= 0) {
      toast.error(`"${product.name}" no tiene stock disponible`);
      return;
    }
    const existingIdx = cart.findIndex(
      (l) => l.product.id === product.id && l.productUnitId === null,
    );
    if (existingIdx >= 0) {
      const existing = cart[existingIdx];
      if (existing) {
        updateLineQty(existingIdx, existing.quantity + 1);
      }
      setQ("");
      return;
    }
    if (!product.baseUnitAllowsFraction && product.currentStock < 1) {
      toast.error(`Stock insuficiente para "${product.name}"`);
      return;
    }
    setCart((prev) => [
      ...prev,
      {
        product,
        productUnitId: null,
        quantity: 1,
        quantityInput: "1",
        negotiatedUnitPriceUsd: null,
      },
    ]);
    setQ("");
  };

  const removeLine = (index: number) => {
    setCart((prev) => prev.filter((_, idx) => idx !== index));
  };

  const updateLineQty = (index: number, nextQty: number) => {
    const line = cart[index];
    if (!line || nextQty <= 0) return;
    const unitInfo = getLineUnitInfo(line.product, line.productUnitId);
    if (!unitInfo.allowsFraction && !Number.isInteger(nextQty)) {
      toast.error(`"${line.product.name}" no permite cantidades fraccionadas`);
      return;
    }
    const neededBase = +(nextQty * unitInfo.conversionFactor).toFixed(4);
    if (neededBase > line.product.currentStock) {
      toast.error(
        `Solo hay ${line.product.currentStock} ${line.product.baseUnitAbbreviation} disponibles`,
      );
      return;
    }
    setCart((prev) =>
      prev.map((l, idx) =>
        idx === index
          ? { ...l, quantity: nextQty, quantityInput: String(nextQty) }
          : l,
      ),
    );
  };

  const handleQuantityInputChange = (index: number, raw: string) => {
    const line = cart[index];
    if (!line) return;
    if (raw.trim() === "") {
      setCart((prev) =>
        prev.map((l, idx) =>
          idx === index ? { ...l, quantity: 0, quantityInput: "" } : l,
        ),
      );
      return;
    }
    const parsed = Number(raw);
    if (!Number.isFinite(parsed) || parsed < 0) {
      return;
    }
    if (parsed === 0) {
      setCart((prev) =>
        prev.map((l, idx) =>
          idx === index ? { ...l, quantity: 0, quantityInput: raw } : l,
        ),
      );
      return;
    }
    const unitInfo = getLineUnitInfo(line.product, line.productUnitId);
    if (!unitInfo.allowsFraction && !Number.isInteger(parsed)) {
      toast.error(`"${line.product.name}" no permite cantidades fraccionadas`);
      return;
    }
    const neededBase = +(parsed * unitInfo.conversionFactor).toFixed(4);
    if (neededBase > line.product.currentStock) {
      toast.error(
        `Solo hay ${line.product.currentStock} ${line.product.baseUnitAbbreviation} disponibles`,
      );
      return;
    }
    setCart((prev) =>
      prev.map((l, idx) =>
        idx === index ? { ...l, quantity: parsed, quantityInput: raw } : l,
      ),
    );
  };

  const updateLineUnit = (index: number, nextUnitId: number | null) => {
    const line = cart[index];
    if (!line) return;
    const unitInfo = getLineUnitInfo(line.product, nextUnitId);
    const neededBase = +(line.quantity * unitInfo.conversionFactor).toFixed(4);
    if (neededBase > line.product.currentStock) {
      toast.error(
        `Stock insuficiente para esa presentación (disponible: ${line.product.currentStock} ${line.product.baseUnitAbbreviation})`,
      );
      return;
    }
    setCart((prev) =>
      prev.map((l, idx) =>
        idx === index
          ? { ...l, productUnitId: nextUnitId, negotiatedUnitPriceUsd: null }
          : l,
      ),
    );
  };

  const updateLineNegotiatedPrice = (index: number, raw: string) => {
    if (!isAdmin) return;
    const trimmed = raw.trim();
    const parsed = trimmed === "" ? null : Number(trimmed);
    if (parsed !== null && (!(parsed > 0) || Number.isNaN(parsed))) {
      return;
    }
    setCart((prev) =>
      prev.map((l, idx) =>
        idx === index ? { ...l, negotiatedUnitPriceUsd: parsed } : l,
      ),
    );
  };

  const addPayment = () => {
    if (!activeMethod) {
      toast.error("No hay métodos de pago disponibles");
      return;
    }
    const n = Number(amount);
    if (!(n > 0) || Number.isNaN(n)) {
      toast.error("Monto inválido");
      return;
    }
    setPayments((prev) => [
      ...prev,
      {
        paymentMethodId: activeMethod.id,
        paymentMethodName: activeMethod.name,
        currency: activeMethod.currency,
        amount: +n.toFixed(4),
        reference: reference.trim() || null,
      },
    ]);
    setAmount("");
    setReference("");
  };

  const quickCustomerMutation = useMutation({
    mutationFn: createCustomer,
    onSuccess: (created) => {
      toast.success(`Cliente "${created.name}" registrado`);
      queryClient.invalidateQueries({ queryKey: ["customers"] });
      setSelectedCustomerId(created.id);
      setQuickName("");
      setQuickDoc("");
      setQuickPhone("");
      setQuickCustomerOpen(false);
    },
    onError: (error: Error) => {
      toast.error(error.message || "No se pudo crear el cliente");
    },
  });

  const createSaleMutation = useMutation({
    mutationFn: createSale,
    onSuccess: (created) => {
      toast.success(
        created.paymentCondition === "CREDIT"
          ? `Venta a crédito ${created.receiptNumber} registrada`
          : `Venta ${created.receiptNumber} confirmada`,
      );
      setReceipt(created);
      setCart([]);
      setPayments([]);
      setAmount("");
      setReference("");
      setDueDate("");
      queryClient.invalidateQueries({ queryKey: ["products"] });
      queryClient.invalidateQueries({ queryKey: ["sales"] });
      queryClient.invalidateQueries({ queryKey: ["cash-summary"] });
      queryClient.invalidateQueries({ queryKey: ["inventory-movements"] });
      queryClient.invalidateQueries({ queryKey: ["accounts-receivable"] });
    },
    onError: (error: Error) => {
      toast.error(error.message || "No se pudo registrar la venta");
    },
  });

  const confirmSale = () => {
    if (!cart.length) {
      toast.error("Carrito vacío");
      return;
    }
    if (cart.some((l) => l.quantity <= 0)) {
      toast.error("Ingresa una cantidad válida mayor a cero para todos los productos");
      return;
    }

    const itemsPayload = cart.map((line) => ({
      productId: line.product.id,
      productUnitId: line.productUnitId,
      quantity: line.quantity,
      negotiatedUnitPriceUsd:
        isAdmin && line.negotiatedUnitPriceUsd !== null
          ? line.negotiatedUnitPriceUsd
          : null,
    }));

    if (paymentCondition === "CREDIT") {
      if (!selectedCustomerId) {
        toast.error("Selecciona un cliente para la venta a crédito");
        return;
      }
      createSaleMutation.mutate({
        items: itemsPayload,
        payments: [],
        paymentCondition: "CREDIT",
        customerId: Number(selectedCustomerId),
        currency: creditCurrency,
        dueDate: dueDate || null,
      });
      return;
    }

    if (sum.remainingUsd > 0) {
      toast.error("Falta saldo por cobrar");
      return;
    }
    createSaleMutation.mutate({
      items: itemsPayload,
      paymentCondition: "CASH",
      payments: payments.map((p) => ({
        paymentMethodId: p.paymentMethodId,
        amount: p.amount,
        reference: p.reference,
      })),
    });
  };

  const openReceiptById = async (saleId: number) => {
    try {
      const detail = await fetchSaleDetail(saleId);
      setReceipt(detail);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "No se pudo cargar el comprobante");
    }
  };

  return (
    <>
      <PageHeader
        title="Punto de venta"
        subtitle="Venta al contado con pago mixto en USD y VES"
      />

      <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_420px]">
        <div className="space-y-4">
          <div className="relative">
            <Input
              autoFocus
              placeholder="Buscar producto por código o nombre…"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              aria-label="Buscar producto"
            />
            {term.length > 0 && (
              <div className="absolute z-20 mt-1 max-h-80 w-full overflow-y-auto rounded-md border bg-popover shadow-md">
                {searchResults.length === 0 ? (
                  <p className="px-3 py-3 text-sm text-muted-foreground">
                    Sin resultados para "{term}"
                  </p>
                ) : (
                  searchResults.slice(0, 10).map((p) => {
                    const blocked = p.pricePending || p.salePrice <= 0 || p.currentStock <= 0;
                    return (
                      <button
                        key={p.id}
                        type="button"
                        onClick={() => addProductToCart(p)}
                        className={`flex w-full items-center justify-between gap-3 border-b px-3 py-2 text-left text-sm last:border-b-0 ${
                          blocked ? "bg-muted/40 text-muted-foreground" : "hover:bg-accent"
                        }`}
                      >
                        <div className="min-w-0">
                          <p className="truncate font-medium text-foreground">
                            <span className="mr-1.5 font-mono text-xs text-muted-foreground">
                              {p.code}
                            </span>
                            {p.name}
                          </p>
                          <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs">
                            <span className="tabular-nums">
                              Stock: {p.currentStock} {p.baseUnitAbbreviation}
                            </span>
                            {p.pricePending && (
                              <Badge variant="outline" className="border-warning text-warning">
                                Precio pendiente
                              </Badge>
                            )}
                            {!p.pricePending && p.currentStock <= 0 && (
                              <Badge variant="destructive">Sin stock</Badge>
                            )}
                            {!p.pricePending && p.offerPriceUsd !== null && (
                              <Badge variant="secondary" className="gap-1">
                                <Tag className="size-3" />
                                Oferta USD: {fmtUsd(p.offerPriceUsd)}
                              </Badge>
                            )}
                          </div>
                        </div>
                        <div className="shrink-0 text-right tabular-nums">
                          <p className="font-semibold text-foreground">
                            {p.pricePending ? "—" : fmtUsd(p.salePrice)}
                          </p>
                          {!p.pricePending && rate > 0 && (
                            <p className="text-xs text-muted-foreground">
                              {fmtVes(p.salePrice * rate)}
                            </p>
                          )}
                        </div>
                      </button>
                    );
                  })
                )}
              </div>
            )}
          </div>

          {hasAnyOfferProduct && !usdOfferEligible && (
            <div className="rounded-md border border-warning bg-warning/10 px-3 py-2 text-xs text-foreground">
              {hasVesPayment
                ? "El precio de oferta en divisas aplica solo para pagos 100% USD. Al combinar o pagar en Bs., se aplica el precio regular."
                : "El método seleccionado es en Bs. El precio de oferta aplica solo para pagos 100% USD."}
            </div>
          )}

          <Card>
            <CardHeader>
              <CardTitle className="text-base">Carrito</CardTitle>
            </CardHeader>
            <CardContent className="space-y-3">
              {pricedLines.length === 0 && (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  Agrega productos con el buscador
                </p>
              )}
              {pricedLines.map(({ line, unitInfo, pricing }, index) => {
                const sellableUnits = line.product.units.filter((u) => u.canSell);
                return (
                  <div
                    key={`${line.product.id}-${line.productUnitId ?? "base"}-${index}`}
                    className="space-y-2 border-b pb-3 text-sm last:border-b-0 last:pb-0"
                  >
                    <div className="grid grid-cols-[minmax(0,1fr)_auto_auto_auto] items-center gap-3">
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5">
                          <p className="truncate font-medium">{line.product.name}</p>
                          {!unitInfo.allowsFraction && (
                            <Badge variant="outline" className="text-[10px]">
                              Solo enteros
                            </Badge>
                          )}
                          {pricing.offerApplied && (
                            <Badge variant="secondary" className="text-[10px]">
                              Oferta USD
                            </Badge>
                          )}
                        </div>
                        <p className="text-xs text-muted-foreground tabular-nums">
                          {fmtUsd(pricing.effectiveUnitPrice)} / {unitInfo.abbreviation} · disp.{" "}
                          {line.product.currentStock} {line.product.baseUnitAbbreviation}
                        </p>
                      </div>

                      <div className="flex items-center gap-1">
                        <Button
                          size="icon"
                          variant="outline"
                          className="size-7"
                          disabled={line.quantity <= 1}
                          onClick={() => updateLineQty(index, +(line.quantity - 1).toFixed(4))}
                          aria-label="Restar"
                        >
                          <Minus className="size-3" />
                        </Button>
                        <Input
                          className="h-7 w-16 text-center tabular-nums"
                          type="number"
                          step={unitInfo.allowsFraction ? "0.1" : "1"}
                          min={unitInfo.allowsFraction ? "0.01" : "1"}
                          aria-label={`Cantidad ${line.product.name}`}
                          value={line.quantityInput}
                          onChange={(e) => handleQuantityInputChange(index, e.target.value)}
                        />
                        <Button
                          size="icon"
                          variant="outline"
                          className="size-7"
                          onClick={() => updateLineQty(index, +(line.quantity + 1).toFixed(4))}
                          aria-label="Sumar"
                        >
                          <Plus className="size-3" />
                        </Button>
                      </div>

                      <div className="text-right tabular-nums">
                        <p className="font-medium">{fmtUsd(pricing.lineTotal)}</p>
                        <p className="text-xs text-muted-foreground">
                          {fmtVes(pricing.lineTotal * rate)}
                        </p>
                      </div>

                      <Button
                        size="icon"
                        variant="ghost"
                        onClick={() => removeLine(index)}
                        aria-label="Quitar"
                      >
                        <Trash2 className="size-4" />
                      </Button>
                    </div>

                    {(sellableUnits.length > 0 || isAdmin) && (
                      <div className="flex flex-wrap items-center gap-3 pl-1 text-xs">
                        {sellableUnits.length > 0 && (
                          <div className="flex items-center gap-1.5">
                            <span className="text-muted-foreground">Presentación:</span>
                            <select
                              aria-label={`Presentación ${line.product.name}`}
                              className="h-7 rounded border border-input bg-card px-2 text-xs"
                              value={line.productUnitId ?? ""}
                              onChange={(e) =>
                                updateLineUnit(
                                  index,
                                  e.target.value === "" ? null : Number(e.target.value),
                                )
                              }
                            >
                              <option value="">
                                {line.product.baseUnitName} ({line.product.baseUnitAbbreviation})
                              </option>
                              {sellableUnits.map((u) => (
                                <option key={u.id} value={u.id}>
                                  {u.unitName} (×{u.conversionFactorToBase}{" "}
                                  {line.product.baseUnitAbbreviation})
                                </option>
                              ))}
                            </select>
                          </div>
                        )}

                        {isAdmin && (
                          <div className="flex items-center gap-1.5">
                            <span className="text-muted-foreground">Precio negociado (USD):</span>
                            <Input
                              type="number"
                              step="0.01"
                              min="0.01"
                              placeholder={String(pricing.catalogUnitPrice)}
                              aria-label={`Precio negociado ${line.product.name}`}
                              className="h-7 w-24 text-xs tabular-nums"
                              value={line.negotiatedUnitPriceUsd ?? ""}
                              onChange={(e) =>
                                updateLineNegotiatedPrice(index, e.target.value)
                              }
                            />
                          </div>
                        )}
                      </div>
                    )}
                  </div>
                );
              })}
            </CardContent>
          </Card>
        </div>

        <Card className="h-fit">
          <CardHeader>
            <CardTitle className="text-base">Cobro</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4 text-sm">
            <div className="grid grid-cols-2 gap-2" role="group" aria-label="Condición de venta">
              <Button
                type="button"
                variant={paymentCondition === "CASH" ? "default" : "outline"}
                onClick={() => setPaymentCondition("CASH")}
              >
                Contado
              </Button>
              <Button
                type="button"
                variant={paymentCondition === "CREDIT" ? "default" : "outline"}
                onClick={() => setPaymentCondition("CREDIT")}
              >
                Crédito
              </Button>
            </div>

            <div className="rounded-md bg-primary p-4 text-primary-foreground">
              <p className="text-xs opacity-80">Total</p>
              <p className="text-2xl font-semibold tabular-nums">{fmtUsd(totalUsd)}</p>
              <p className="tabular-nums opacity-90">{fmtVes(totalUsd * rate)}</p>
            </div>

            {paymentCondition === "CREDIT" ? (
              <div className="space-y-3">
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <label className="text-xs font-medium text-muted-foreground" htmlFor="pos-customer">
                      Cliente (obligatorio)
                    </label>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      className="h-6 px-2 text-xs"
                      onClick={() => setQuickCustomerOpen(true)}
                    >
                      <UserPlus className="mr-1 size-3" />
                      Nuevo cliente
                    </Button>
                  </div>
                  <select
                    id="pos-customer"
                    aria-label="Cliente"
                    className="h-9 w-full rounded-md border border-input bg-card px-3"
                    value={selectedCustomerId}
                    onChange={(e) =>
                      setSelectedCustomerId(e.target.value ? Number(e.target.value) : "")
                    }
                  >
                    <option value="">Seleccionar cliente...</option>
                    {customers.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name}
                        {c.documentId ? ` (${c.documentId})` : ""}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="space-y-1.5">
                  <label className="text-xs font-medium text-muted-foreground" htmlFor="pos-credit-currency">
                    Moneda única del crédito (sin mezcla)
                  </label>
                  <select
                    id="pos-credit-currency"
                    aria-label="Moneda del crédito"
                    className="h-9 w-full rounded-md border border-input bg-card px-3"
                    value={creditCurrency}
                    onChange={(e) => setCreditCurrency(e.target.value as "USD" | "VES")}
                  >
                    <option value="USD">USD (100% Divisas)</option>
                    <option value="VES">VES (100% Bolívares)</option>
                  </select>
                </div>

                <div className="space-y-1.5">
                  <label className="text-xs font-medium text-muted-foreground" htmlFor="pos-due-date">
                    Fecha de vencimiento (opcional)
                  </label>
                  <Input
                    id="pos-due-date"
                    type="date"
                    aria-label="Fecha de vencimiento"
                    value={dueDate}
                    onChange={(e) => setDueDate(e.target.value)}
                  />
                </div>

                <div className="rounded-md border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900">
                  <p className="font-semibold">
                    Saldo a generar:{" "}
                    {creditCurrency === "USD"
                      ? fmtUsd(totalUsd)
                      : fmtVes(totalUsd * rate)}
                  </p>
                  <p className="mt-0.5">
                    Los créditos se registran en moneda única ({creditCurrency}) y se abonan en{" "}
                    <span className="font-medium">Cuentas por cobrar</span>.
                  </p>
                </div>

                <Button
                  className="w-full"
                  size="lg"
                  onClick={confirmSale}
                  disabled={
                    !cart.length ||
                    cart.some((l) => l.quantity <= 0) ||
                    !selectedCustomerId ||
                    createSaleMutation.isPending
                  }
                >
                  {createSaleMutation.isPending
                    ? "Procesando..."
                    : "Confirmar venta a crédito"}
                </Button>
              </div>
            ) : (
              <>
                <div className="space-y-2">
                  <select
                    className="h-9 w-full rounded-md border border-input bg-card px-3"
                    value={activeMethod?.id ?? ""}
                    onChange={(e) => setSelectedMethodId(Number(e.target.value))}
                    aria-label="Método de pago"
                  >
                    {paymentMethods.map((m) => (
                      <option key={m.id} value={m.id}>
                        {m.name} ({m.currency})
                      </option>
                    ))}
                  </select>

                  <Input
                    placeholder="Referencia (opcional)"
                    value={reference}
                    onChange={(e) => setReference(e.target.value)}
                    maxLength={120}
                    aria-label="Referencia de pago"
                  />

                  <div className="flex gap-2">
                    <Input
                      type="number"
                      step="0.01"
                      placeholder={`Monto en ${activeMethod?.currency ?? "USD"}`}
                      value={amount}
                      onChange={(e) => setAmount(e.target.value)}
                      aria-label="Monto"
                    />
                    <Button
                      type="button"
                      variant="outline"
                      onClick={() =>
                        setAmount(
                          String(
                            (activeMethod?.currency ?? "USD") === "USD"
                              ? sum.remainingUsd
                              : +(sum.remainingUsd * rate).toFixed(2),
                          ),
                        )
                      }
                    >
                      Restante
                    </Button>
                    <Button type="button" onClick={addPayment}>
                      Agregar
                    </Button>
                  </div>
                </div>

                {payments.map((p, i) => (
                  <div
                    key={`${p.paymentMethodId}-${i}`}
                    className="flex items-center justify-between rounded border px-3 py-1.5"
                  >
                    <div>
                      <span>{p.paymentMethodName}</span>
                      {p.reference && (
                        <span className="ml-1.5 text-xs text-muted-foreground">
                          ({p.reference})
                        </span>
                      )}
                    </div>
                    <span className="flex items-center gap-2 tabular-nums">
                      {p.currency === "USD" ? fmtUsd(p.amount) : fmtVes(p.amount)}
                      <button
                        type="button"
                        onClick={() => setPayments((ps) => ps.filter((_, j) => j !== i))}
                        aria-label="Quitar pago"
                      >
                        <Trash2 className="size-3.5" />
                      </button>
                    </span>
                  </div>
                ))}

                <div className="space-y-1 border-t pt-3 tabular-nums">
                  <div className="flex justify-between">
                    <span>Pagado</span>
                    <span>
                      {fmtUsd(sum.paidUsd)} · {fmtVes(sum.paidUsd * rate)}
                    </span>
                  </div>
                  <div
                    className={`flex justify-between font-semibold ${
                      sum.remainingUsd > 0 ? "text-destructive" : ""
                    }`}
                  >
                    <span>Restante</span>
                    <span>
                      {fmtUsd(sum.remainingUsd)} · {fmtVes(sum.remainingUsd * rate)}
                    </span>
                  </div>
                  {sum.changeUsd > 0 && (
                    <div className="flex justify-between font-semibold text-success">
                      <span>Vuelto</span>
                      <span>
                        {fmtUsd(sum.changeUsd)} · {fmtVes(sum.changeUsd * rate)}
                      </span>
                    </div>
                  )}
                </div>

                <Button
                  className="w-full"
                  size="lg"
                  onClick={confirmSale}
                  disabled={
                    !cart.length ||
                    cart.some((l) => l.quantity <= 0) ||
                    sum.remainingUsd > 0 ||
                    createSaleMutation.isPending
                  }
                >
                  {createSaleMutation.isPending ? "Procesando..." : "Confirmar venta"}
                </Button>
              </>
            )}
          </CardContent>
        </Card>
      </div>

      <Card className="mt-6">
        <CardHeader>
          <CardTitle className="text-base">Ventas de hoy</CardTitle>
        </CardHeader>
        <CardContent>
          {todaySales.length === 0 ? (
            <p className="py-4 text-center text-sm text-muted-foreground">
              Aún no hay ventas registradas hoy.
            </p>
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Comprobante</TableHead>
                  <TableHead>Hora</TableHead>
                  <TableHead>Cajero</TableHead>
                  <TableHead>Moneda</TableHead>
                  <TableHead className="text-right">Tasa del día</TableHead>
                  <TableHead>Estado</TableHead>
                  <TableHead className="text-right">Total</TableHead>
                  <TableHead className="text-right">Acciones</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {todaySales.map((s) => (
                  <TableRow key={s.id}>
                    <TableCell className="font-mono text-xs font-medium">
                      {s.receiptNumber}
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {fmtDate(s.registeredAt)}
                    </TableCell>
                    <TableCell className="text-xs">{s.createdByFullName}</TableCell>
                    <TableCell>
                      <Badge variant="secondary">{s.currency}</Badge>
                    </TableCell>
                    <TableCell className="text-right text-xs tabular-nums text-muted-foreground">
                      {fmtVes(s.exchangeRateValue)}
                    </TableCell>
                    <TableCell>
                      {s.saleStatus === "CANCELLED" ? (
                        <Badge variant="destructive">Anulada</Badge>
                      ) : (
                        <Badge variant="outline" className="border-emerald-600 text-emerald-700">
                          Confirmada
                        </Badge>
                      )}
                    </TableCell>
                    <TableCell className="text-right tabular-nums">
                      <div className="font-medium">{fmtUsd(s.totalAmountUsd)}</div>
                      <div className="text-xs text-muted-foreground">
                        {fmtVes(s.totalVes)}
                      </div>
                    </TableCell>
                    <TableCell className="text-right">
                      <div className="flex justify-end gap-1.5">
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => openReceiptById(s.id)}
                        >
                          <Receipt className="mr-1 size-3.5" />
                          Comprobante
                        </Button>
                        {isAdmin && s.saleStatus === "CONFIRMED" && (
                          <Button
                            size="sm"
                            variant="destructive"
                            onClick={() => setCancelTarget(s)}
                          >
                            <Ban className="mr-1 size-3.5" />
                            Anular
                          </Button>
                        )}
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </CardContent>
      </Card>

      <SaleReceiptDialog
        sale={receipt}
        open={!!receipt}
        onOpenChange={(open) => !open && setReceipt(null)}
        closeLabel="Nueva venta"
        canCancel={isAdmin}
        onRequestCancel={(sale) => {
          setReceipt(null);
          setCancelTarget({
            id: sale.id,
            receiptNumber: sale.receiptNumber,
            saleDate: sale.saleDate,
            registeredAt: sale.registeredAt,
            currency: sale.currency,
            exchangeRateValue: sale.exchangeRateValue,
            totalOriginalAmount: sale.totalOriginalAmount,
            totalAmountUsd: sale.totalAmountUsd,
            totalVes: sale.totalVes,
            paymentCondition: sale.paymentCondition,
            saleStatus: sale.saleStatus,
            createdByUsername: sale.createdByUsername,
            createdByFullName: sale.createdByFullName,
            itemsCount: sale.items.length,
            cancelledAt: sale.cancelledAt,
            cancellationReason: sale.cancellationReason,
          });
        }}
      />

      {isAdmin && (
        <CancelSaleDialog
          sale={cancelTarget}
          open={!!cancelTarget}
          onOpenChange={(open) => !open && setCancelTarget(null)}
          onCancelled={(updated) => {
            setReceipt(updated);
            queryClient.invalidateQueries({ queryKey: ["sales"] });
            queryClient.invalidateQueries({ queryKey: ["products"] });
            queryClient.invalidateQueries({ queryKey: ["cash-summary"] });
            queryClient.invalidateQueries({ queryKey: ["inventory-movements"] });
            queryClient.invalidateQueries({ queryKey: ["accounts-receivable"] });
          }}
        />
      )}

      <Dialog open={quickCustomerOpen} onOpenChange={setQuickCustomerOpen}>
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Nuevo cliente rápido</DialogTitle>
          </DialogHeader>
          <div className="space-y-3 text-sm">
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="quick-cust-name">
                Nombre o razón social *
              </label>
              <Input
                id="quick-cust-name"
                value={quickName}
                onChange={(e) => setQuickName(e.target.value)}
                placeholder="Ej. Constructora Los Andes C.A."
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="quick-cust-doc">
                  Cédula / RIF
                </label>
                <Input
                  id="quick-cust-doc"
                  value={quickDoc}
                  onChange={(e) => setQuickDoc(e.target.value)}
                  placeholder="V-12345678"
                />
              </div>
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="quick-cust-phone">
                  Teléfono
                </label>
                <Input
                  id="quick-cust-phone"
                  value={quickPhone}
                  onChange={(e) => setQuickPhone(e.target.value)}
                  placeholder="0414-0000000"
                />
              </div>
            </div>
          </div>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => setQuickCustomerOpen(false)}>
              Cancelar
            </Button>
            <Button
              type="button"
              disabled={!quickName.trim() || quickCustomerMutation.isPending}
              onClick={() =>
                quickCustomerMutation.mutate({
                  name: quickName.trim(),
                  documentId: quickDoc.trim() || null,
                  phone: quickPhone.trim() || null,
                })
              }
            >
              {quickCustomerMutation.isPending ? "Guardando..." : "Guardar cliente"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}
