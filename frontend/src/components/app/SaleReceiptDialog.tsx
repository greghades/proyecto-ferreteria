import { Printer, Ban } from "lucide-react";
import type { SaleDetailDto } from "@/services/api";
import { fmtDate, fmtUsd, fmtVes } from "@/lib/store";
import { printThermalReceipt58mm } from "@/lib/print-receipt";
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
      <DialogContent className="max-w-md max-h-[90vh] overflow-y-auto print:max-w-none print:border-0 print:shadow-none print:p-0">
        <DialogHeader className="print:hidden">
          <DialogTitle className="flex items-center justify-between gap-2 pr-6">
            <span>Comprobante de venta {sale?.receiptNumber ?? ""}</span>
            <Badge variant="outline" className="text-[10px] font-normal">
              Formato térmico 58 mm
            </Badge>
          </DialogTitle>
        </DialogHeader>

        {sale && (
          <div className="printable-receipt mx-auto w-full max-w-[260px] space-y-2 rounded-md border bg-white p-3 font-mono text-[11px] leading-snug text-black print:border-0 print:p-2">
            <div className="flex flex-col items-center border-b border-dashed border-zinc-400 pb-2 text-center">
              <img
                src="/logo-vm.png"
                alt="Ferretería V&M"
                className="mb-1 h-9 w-auto object-contain grayscale contrast-150"
              />
              <p className="text-xs font-bold tracking-tight">Ferretería V&amp;M</p>
              <p className="text-[10px] italic text-zinc-700">Construimos tus sueños</p>
              <p className="mt-1 border border-black px-1.5 py-0.5 text-[9px] font-bold uppercase">
                COMPROBANTE INTERNO (NO FISCAL)
              </p>
            </div>

            <div className="space-y-0.5 border-b border-dashed border-zinc-400 pb-2 text-[10px]">
              <div className="flex justify-between gap-2">
                <span className="text-zinc-600">Nro.:</span>
                <span className="font-bold">{sale.receiptNumber}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-zinc-600">Fecha:</span>
                <span>{fmtDate(sale.registeredAt)}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-zinc-600">Cajero:</span>
                <span className="text-right">{sale.createdByFullName}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-zinc-600">Tasa BCV:</span>
                <span className="tabular-nums">{fmtVes(sale.exchangeRateValue)}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-zinc-600">Condición:</span>
                <span>
                  {sale.paymentCondition === "CREDIT" ? "Crédito" : "Contado"} · {sale.currency}
                </span>
              </div>
              <div className="flex items-center justify-between gap-2 pt-0.5">
                <span className="text-zinc-600">Estado:</span>
                {sale.saleStatus === "CANCELLED" ? (
                  <Badge variant="destructive" className="h-4 px-1.5 text-[9px]">
                    ANULADA
                  </Badge>
                ) : (
                  <Badge
                    variant="outline"
                    className="h-4 border-emerald-600 px-1.5 text-[9px] text-emerald-700"
                  >
                    CONFIRMADA
                  </Badge>
                )}
              </div>
              {sale.customerName && (
                <div className="flex justify-between gap-2">
                  <span className="text-zinc-600">Cliente:</span>
                  <span className="text-right font-medium">{sale.customerName}</span>
                </div>
              )}
              {sale.dueDate && (
                <div className="flex justify-between gap-2">
                  <span className="text-zinc-600">Vence:</span>
                  <span>{sale.dueDate}</span>
                </div>
              )}
            </div>

            {sale.saleStatus === "CANCELLED" && sale.cancellationReason && (
              <div className="receipt-section border border-red-400 bg-red-50 p-1.5 text-[10px] text-red-900">
                <span className="font-bold">Motivo anulación: </span>
                {sale.cancellationReason}
              </div>
            )}

            <div className="space-y-1.5 border-b border-dashed border-zinc-400 pb-2">
              <p className="text-[9px] font-bold uppercase text-zinc-600">Detalle</p>
              {sale.items.map((item) => {
                const tags = [
                  item.productCode,
                  item.offerApplied ? "Oferta USD" : null,
                  item.negotiatedUnitPrice !== null ? "Precio autorizado" : null,
                ]
                  .filter(Boolean)
                  .join(" · ");

                return (
                  <div key={item.id} className="receipt-item space-y-0.5 text-[10px] tabular-nums">
                    <p className="font-bold leading-tight break-words text-black">
                      {item.productName}
                    </p>
                    {tags && <p className="text-[9px] text-zinc-600">{tags}</p>}
                    <div className="flex justify-between gap-2">
                      <span>
                        {item.quantityEntered} {item.unitAbbreviation} ×{" "}
                        {fmtUsd(item.effectiveUnitPrice)}
                      </span>
                      <span className="font-bold">{fmtUsd(item.lineTotal)}</span>
                    </div>
                  </div>
                );
              })}
            </div>

            <div className="receipt-section space-y-0.5 border-b border-dashed border-zinc-400 pb-2 tabular-nums">
              <div className="flex justify-between gap-2 text-xs font-bold">
                <span>Total USD</span>
                <span className="whitespace-nowrap">{fmtUsd(sale.totalAmountUsd)}</span>
              </div>
              <div className="flex justify-between gap-2 text-[11px] font-semibold">
                <span>Total Bs.</span>
                <span className="whitespace-nowrap">
                  {fmtVes(sale.totalVes).replace(/^Bs\.\s*/i, "")}
                </span>
              </div>
            </div>

            <div className="receipt-section space-y-0.5 border-b border-dashed border-zinc-400 pb-2 tabular-nums text-[10px]">
              {sale.paymentCondition === "CREDIT" && sale.payments.length === 0 ? (
                <p className="font-semibold text-amber-800">
                  Venta a crédito · Saldo pendiente en Cuentas por Cobrar ({sale.currency})
                </p>
              ) : (
                <>
                  <p className="text-[9px] font-bold uppercase text-zinc-600">
                    Pagos recibidos
                  </p>
                  {sale.payments.map((p) => (
                    <div key={p.id} className="flex justify-between gap-2">
                      <span className="break-words">
                        {p.paymentMethodName}
                        {p.reference ? ` (Ref: ${p.reference})` : ""}
                      </span>
                      <span className="whitespace-nowrap">
                        {p.currency === "USD" ? fmtUsd(p.amount) : fmtVes(p.amount)}
                      </span>
                    </div>
                  ))}
                  {sale.changeUsd > 0 && (
                    <div className="flex justify-between pt-0.5 font-bold text-emerald-800">
                      <span>Vuelto</span>
                      <span>
                        {fmtUsd(sale.changeUsd)} · {fmtVes(sale.changeVes)}
                      </span>
                    </div>
                  )}
                </>
              )}
            </div>

            <p className="pt-0.5 text-center text-[9px] text-zinc-700">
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
              onClick={() => {
                if (sale) void printThermalReceipt58mm(sale);
              }}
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
