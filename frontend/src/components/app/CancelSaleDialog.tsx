import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { toast } from "sonner";
import { cancelSale, type SaleDetailDto, type SaleSummaryDto } from "@/services/api";
import { fmtUsd } from "@/lib/store";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

type CancelSaleTarget = Pick<SaleSummaryDto, "id" | "receiptNumber" | "totalAmountUsd">;

type CancelSaleDialogProps = {
  sale: CancelSaleTarget | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onCancelled: (updated: SaleDetailDto) => void;
};

export function CancelSaleDialog({
  sale,
  open,
  onOpenChange,
  onCancelled,
}: CancelSaleDialogProps) {
  const [reason, setReason] = useState("");

  const mutation = useMutation({
    mutationFn: (payload: { saleId: number; reason: string }) =>
      cancelSale(payload.saleId, { reason: payload.reason }),
    onSuccess: (updated) => {
      toast.success(`Venta ${updated.receiptNumber} anulada y stock restaurado`);
      setReason("");
      onOpenChange(false);
      onCancelled(updated);
    },
    onError: (error: Error) => {
      toast.error(error.message || "No se pudo anular la venta");
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!sale) return;
    const trimmed = reason.trim();
    if (!trimmed) {
      toast.error("El motivo de anulación es obligatorio");
      return;
    }
    mutation.mutate({ saleId: sale.id, reason: trimmed });
  };

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        if (!next) setReason("");
        onOpenChange(next);
      }}
    >
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>Anular venta {sale?.receiptNumber}</DialogTitle>
          <DialogDescription>
            Esta acción devolverá automáticamente el stock al inventario y quedará registrada en la auditoría.
          </DialogDescription>
        </DialogHeader>
        <form onSubmit={handleSubmit} className="space-y-4">
          {sale && (
            <p className="text-sm text-muted-foreground">
              Total de la venta:{" "}
              <span className="font-semibold text-foreground tabular-nums">
                {fmtUsd(sale.totalAmountUsd)}
              </span>
            </p>
          )}
          <div className="space-y-1.5">
            <Label htmlFor="cancel-sale-reason">Motivo de anulación</Label>
            <Input
              id="cancel-sale-reason"
              placeholder="Ej. Error de facturación en mostrador"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              maxLength={500}
              required
            />
          </div>
          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              onClick={() => onOpenChange(false)}
              disabled={mutation.isPending}
            >
              Volver
            </Button>
            <Button
              type="submit"
              variant="destructive"
              disabled={mutation.isPending || !reason.trim()}
            >
              {mutation.isPending ? "Anulando..." : "Confirmar anulación"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
