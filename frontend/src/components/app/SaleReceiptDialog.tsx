import { Printer, Ban } from "lucide-react";
import type { SaleDetailDto } from "@/services/api";
import { fmtDate, fmtUsd, fmtVes } from "@/lib/store";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";

type SaleReceiptDialogProps = {
  sale: SaleDetailDto | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  closeLabel?: string;
  canCancel?: boolean;
  onRequestCancel?: (sale: SaleDetailDto) => void;
};

export function SaleReceiptDialog({
  sale,
  open,
  onOpenChange,
  closeLabel = "Cerrar",
  canCancel = false,
  onRequestCancel,
}: SaleReceiptDialogProps) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto print:max-w-none print:border-0 print:shadow-none print:p-0">
        <DialogHeader className="print:hidden">
          <DialogTitle>
            Comprobante de venta {sale?.receiptNumber ?? ""}
          </DialogTitle>
        </DialogHeader>

        {sale && (
          <div className="printable-receipt space-y-3 rounded-md border bg-white p-4 text-xs text-zinc-900 print:border-0 print:p-2">
            <div className="flex flex-col items-center border-b border-dashed border-zinc-300 pb-3 text-center">
              <img
                src="/logo-vm.png"
                alt="Ferretería V&M"
                className="mb-1.5 h-12 w-auto object-contain print:grayscale"
              />
              <p className="text-sm font-bold tracking-tight">Ferretería V&M</p>
              <p className="text-[11px] italic text-zinc-600">Construimos tus sueños</p>
              <p className="mt-1 rounded border border-zinc-400 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wider">
                COMPROBANTE INTERNO (NO FISCAL)
              </p>
            </div>

            <div className="grid grid-cols-2 gap-1.5 border-b border-dashed border-zinc-300 pb-2.5 text-[11px]">
              <div>
                <span className="text-zinc-500">Nro.: </span>
                <span className="font-mono font-semibold">{sale.receiptNumber}</span>
              </div>
              <div className="text-right">
                <span className="text-zinc-500">Fecha: </span>
                <span>{fmtDate(sale.registeredAt)}</span>
              </div>
              <div>
                <span className="text-zinc-500">Cajero: </span>
                <span>{sale.createdByFullName}</span>
              </div>
              <div className="text-right">
                <span className="text-zinc-500">Tasa BCV: </span>
                <span className="tabular-nums">{fmtVes(sale.exchangeRateValue)}</span>
              </div>
              <div className="col-span-2 flex items-center justify-between pt-1">
                <span>
                  <span className="text-zinc-500">Condición: </span>
                  <span className="font-medium">
                    {sale.paymentCondition === "CREDIT" ? "Crédito" : "Contado"}
                  </span>
                  <span className="mx-1.5 text-zinc-400">·</span>
                  <span className="text-zinc-500">Moneda: </span>
                  <span className="font-medium">{sale.currency}</span>
                </span>
                {sale.saleStatus === "CANCELLED" ? (
                  <Badge variant="destructive" className="text-[10px]">
                    ANULADA
                  </Badge>
                ) : (
                  <Badge variant="outline" className="border-emerald-600 text-emerald-700 text-[10px]">
                    CONFIRMADA
                  </Badge>
                )}
              </div>
              {sale.customerName && (
                <div className="col-span-2 flex items-center justify-between text-[11px]">
                  <span>
                    <span className="text-zinc-500">Cliente: </span>
                    <span className="font-medium">{sale.customerName}</span>
                  </span>
                  {sale.dueDate && (
                    <span>
                      <span className="text-zinc-500">Vence: </span>
                      <span>{sale.dueDate}</span>
                    </span>
                  )}
                </div>
              )}
            </div>

            {sale.saleStatus === "CANCELLED" && sale.cancellationReason && (
              <div className="rounded border border-red-300 bg-red-50 p-2 text-[11px] text-red-800">
                <span className="font-semibold">Motivo anulación: </span>
                {sale.cancellationReason}
              </div>
            )}

            <div className="space-y-1.5 border-b border-dashed border-zinc-300 pb-2.5">
              <div className="grid grid-cols-[1fr_auto_auto] gap-2 text-[10px] font-semibold uppercase text-zinc-500">
                <span>Producto</span>
                <span className="text-right">P. Unit</span>
                <span className="text-right">Subtotal</span>
              </div>
              {sale.items.map((item) => (
                <div
                  key={item.id}
                  className="grid grid-cols-[1fr_auto_auto] items-start gap-2 text-[11px] tabular-nums"
                >
                  <div>
                    <p className="font-medium text-zinc-900">
                      {item.quantityEntered} {item.unitAbbreviation} × {item.productName}
                    </p>
                    <p className="text-[10px] text-zinc-500">
                      {item.productCode}
                      {item.offerApplied ? " · Oferta USD" : ""}
                      {item.negotiatedUnitPrice !== null ? " · Precio autorizado" : ""}
                    </p>
                  </div>
                  <span className="text-right text-zinc-700">
                    {fmtUsd(item.effectiveUnitPrice)}
                  </span>
                  <span className="text-right font-medium text-zinc-900">
                    {fmtUsd(item.lineTotal)}
                  </span>
                </div>
              ))}
            </div>

            <div className="space-y-1 border-b border-dashed border-zinc-300 pb-2.5 tabular-nums">
              <div className="flex justify-between text-sm font-bold">
                <span>Total USD</span>
                <span>{fmtUsd(sale.totalAmountUsd)}</span>
              </div>
              <div className="flex justify-between text-xs font-medium text-zinc-700">
                <span>Total Bs.</span>
                <span>{fmtVes(sale.totalVes)}</span>
              </div>
            </div>

            <div className="space-y-1 border-b border-dashed border-zinc-300 pb-2.5 tabular-nums">
              {sale.paymentCondition === "CREDIT" && sale.payments.length === 0 ? (
                <p className="text-[11px] font-medium text-amber-700">
                  Venta a crédito · Saldo pendiente en Cuentas por Cobrar ({sale.currency})
                </p>
              ) : (
                <>
                  <p className="text-[10px] font-semibold uppercase text-zinc-500">
                    Pagos recibidos
                  </p>
                  {sale.payments.map((p) => (
                    <div key={p.id} className="flex justify-between text-[11px]">
                      <span>
                        {p.paymentMethodName}
                        {p.reference ? ` (Ref: ${p.reference})` : ""}
                      </span>
                      <span>
                        {p.currency === "USD" ? fmtUsd(p.amount) : fmtVes(p.amount)}
                      </span>
                    </div>
                  ))}
                  {sale.changeUsd > 0 && (
                    <div className="flex justify-between pt-1 text-[11px] font-semibold text-emerald-700">
                      <span>Vuelto</span>
                      <span>
                        {fmtUsd(sale.changeUsd)} · {fmtVes(sale.changeVes)}
                      </span>
                    </div>
                  )}
                </>
              )}
            </div>

            <p className="text-center text-[10px] text-zinc-500">
              ¡Gracias por su compra! · Ferretería V&amp;M
            </p>
          </div>
        )}

        <DialogFooter className="gap-2 sm:justify-between print:hidden">
          <div>
            {canCancel && sale && sale.saleStatus === "CONFIRMED" && onRequestCancel && (
              <Button
                type="button"
                variant="destructive"
                size="sm"
                onClick={() => onRequestCancel(sale)}
              >
                <Ban className="mr-1.5 size-3.5" />
                Anular venta
              </Button>
            )}
          </div>
          <div className="flex gap-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => window.print()}
              disabled={!sale}
            >
              <Printer className="mr-1.5 size-4" />
              Imprimir
            </Button>
            <Button type="button" onClick={() => onOpenChange(false)}>
              {closeLabel}
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
