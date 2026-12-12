import { createFileRoute } from "@tanstack/react-router";
import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus, Pencil, Eye, Wallet, Users } from "lucide-react";
import { toast } from "sonner";
import { PageHeader, meta } from "@/components/app/AppShell";
import { useAuth } from "@/lib/auth";
import { fmtDate, fmtUsd, fmtVes } from "@/lib/store";
import {
  createCustomer,
  fetchAccountReceivableDetail,
  fetchAccountsReceivable,
  fetchCustomers,
  fetchPaymentMethods,
  registerCustomerPayment,
  updateCustomer,
  updateCustomerStatus,
  type AccountReceivableStatus,
  type AccountReceivableSummaryDto,
  type CustomerDto,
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

export const Route = createFileRoute("/cobrar")({
  head: () => meta("cuentas por cobrar", "Cuentas por cobrar en moneda única y gestión de clientes."),
  component: CobrarPage,
});

function statusBadge(status: AccountReceivableStatus, overdue: boolean) {
  if (overdue && (status === "UNPAID" || status === "PARTIALLY_PAID")) {
    return <Badge variant="destructive">Vencida</Badge>;
  }
  switch (status) {
    case "UNPAID":
      return <Badge variant="outline" className="border-amber-500 text-amber-700">Pendiente</Badge>;
    case "PARTIALLY_PAID":
      return <Badge variant="secondary">Abonada</Badge>;
    case "PAID":
      return <Badge variant="outline" className="border-emerald-600 text-emerald-700">Pagada</Badge>;
    case "CANCELLED":
      return <Badge variant="destructive">Anulada</Badge>;
  }
}

function fmtAmount(currency: "USD" | "VES", amount: number) {
  return currency === "USD" ? fmtUsd(amount) : fmtVes(amount);
}

function CobrarPage() {
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN";

  const [tab, setTab] = useState<"ar" | "customers">("ar");

  // Filtros CxC
  const [arQ, setArQ] = useState("");
  const [arStatus, setArStatus] = useState<AccountReceivableStatus | "">("");
  const [arCurrency, setArCurrency] = useState<"USD" | "VES" | "">("");
  const [overdueOnly, setOverdueOnly] = useState(false);

  // Detalle / Abono CxC
  const [selectedArId, setSelectedArId] = useState<number | null>(null);
  const [payMethodId, setPayMethodId] = useState<number | "">("");
  const [payAmount, setPayAmount] = useState("");
  const [payRef, setPayRef] = useState("");

  // Clientes
  const [custQ, setCustQ] = useState("");
  const [custDialogOpen, setCustDialogOpen] = useState(false);
  const [editingCustomer, setEditingCustomer] = useState<CustomerDto | null>(null);
  const [custName, setCustName] = useState("");
  const [custDoc, setCustDoc] = useState("");
  const [custPhone, setCustPhone] = useState("");
  const [custEmail, setCustEmail] = useState("");
  const [custAddress, setCustAddress] = useState("");
  const [custNotes, setCustNotes] = useState("");

  const { data: accounts = [], isLoading: loadingAr } = useQuery({
    queryKey: ["accounts-receivable", arQ, arStatus, arCurrency, overdueOnly],
    queryFn: () =>
      fetchAccountsReceivable({
        ...(arQ ? { q: arQ } : {}),
        ...(arStatus ? { status: arStatus } : {}),
        ...(arCurrency ? { currency: arCurrency } : {}),
        overdueOnly,
      }),
  });

  const { data: paymentMethods = [] } = useQuery({
    queryKey: ["payment-methods"],
    queryFn: fetchPaymentMethods,
  });

  const { data: selectedArDetail, isLoading: loadingDetail } = useQuery({
    queryKey: ["accounts-receivable", "detail", selectedArId],
    queryFn: () => fetchAccountReceivableDetail(selectedArId!),
    enabled: selectedArId !== null,
  });

  const { data: customers = [], isLoading: loadingCustomers } = useQuery({
    queryKey: ["customers", "list", custQ, isAdmin],
    queryFn: () =>
      fetchCustomers({
        ...(custQ ? { q: custQ } : {}),
        includeInactive: isAdmin,
      }),
  });

  // KPIs
  const kpis = useMemo(() => {
    let pendingUsd = 0;
    let pendingVes = 0;
    let overdueCount = 0;
    for (const ar of accounts) {
      if (ar.status === "UNPAID" || ar.status === "PARTIALLY_PAID") {
        if (ar.currency === "USD") pendingUsd += ar.outstandingAmount;
        else pendingVes += ar.outstandingAmount;
        if (ar.overdue) overdueCount++;
      }
    }
    return { pendingUsd, pendingVes, overdueCount };
  }, [accounts]);

  // Métodos de pago filtrados estrictamente a la moneda de la deuda
  const compatibleMethods = useMemo(() => {
    if (!selectedArDetail) return [];
    return paymentMethods.filter((m) => m.currency === selectedArDetail.currency);
  }, [paymentMethods, selectedArDetail]);

  const effectiveMethod = useMemo(() => {
    if (!compatibleMethods.length) return undefined;
    return compatibleMethods.find((m) => m.id === payMethodId) ?? compatibleMethods[0];
  }, [compatibleMethods, payMethodId]);

  const registerPayMutation = useMutation({
    mutationFn: ({
      id,
      paymentMethodId,
      amount,
      reference,
    }: {
      id: number;
      paymentMethodId: number;
      amount: number;
      reference: string | null;
    }) => registerCustomerPayment(id, { paymentMethodId, amount, reference }),
    onSuccess: (updated) => {
      toast.success(
        updated.status === "PAID"
          ? `Cuenta ${updated.receiptNumber} liquidada`
          : `Abono registrado en ${updated.receiptNumber}`,
      );
      setPayAmount("");
      setPayRef("");
      queryClient.invalidateQueries({ queryKey: ["accounts-receivable"] });
      queryClient.invalidateQueries({ queryKey: ["cash-summary"] });
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo registrar el abono");
    },
  });

  const saveCustomerMutation = useMutation({
    mutationFn: (payload: {
      id?: number;
      name: string;
      documentId: string | null;
      phone: string | null;
      email: string | null;
      address: string | null;
      notes: string | null;
    }) =>
      payload.id
        ? updateCustomer(payload.id, payload)
        : createCustomer(payload),
    onSuccess: (saved) => {
      toast.success(`Cliente "${saved.name}" guardado`);
      setCustDialogOpen(false);
      queryClient.invalidateQueries({ queryKey: ["customers"] });
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo guardar el cliente");
    },
  });

  const toggleStatusMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) =>
      updateCustomerStatus(id, active),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["customers"] });
    },
    onError: (err: Error) => {
      toast.error(err.message || "No se pudo cambiar el estado del cliente");
    },
  });

  const openCustomerDialog = (customer?: CustomerDto) => {
    setEditingCustomer(customer ?? null);
    setCustName(customer?.name ?? "");
    setCustDoc(customer?.documentId ?? "");
    setCustPhone(customer?.phone ?? "");
    setCustEmail(customer?.email ?? "");
    setCustAddress(customer?.address ?? "");
    setCustNotes(customer?.notes ?? "");
    setCustDialogOpen(true);
  };

  const handleOpenArDetail = (ar: AccountReceivableSummaryDto) => {
    setSelectedArId(ar.id);
    setPayMethodId("");
    setPayAmount("");
    setPayRef("");
  };

  const handleSubmitPayment = () => {
    if (!selectedArDetail || !effectiveMethod) return;
    const n = Number(payAmount);
    if (!(n > 0) || Number.isNaN(n)) {
      toast.error("Ingresa un monto válido mayor a cero");
      return;
    }
    if (n > selectedArDetail.outstandingAmount) {
      toast.error("El abono no puede superar el saldo pendiente");
      return;
    }
    registerPayMutation.mutate({
      id: selectedArDetail.id,
      paymentMethodId: effectiveMethod.id,
      amount: +n.toFixed(4),
      reference: payRef.trim() || null,
    });
  };

  return (
    <>
      <PageHeader
        title="Cuentas por cobrar"
        subtitle="Cuentas por cobrar en moneda única (USD o VES) y cartera de clientes."
      >
        <div className="flex gap-2">
          <Button
            variant={tab === "ar" ? "default" : "outline"}
            onClick={() => setTab("ar")}
          >
            <Wallet className="mr-1.5 size-4" />
            Cuentas por Cobrar
          </Button>
          <Button
            variant={tab === "customers" ? "default" : "outline"}
            onClick={() => setTab("customers")}
          >
            <Users className="mr-1.5 size-4" />
            Clientes
          </Button>
        </div>
      </PageHeader>

      {tab === "ar" ? (
        <div className="space-y-4">
          <div className="grid gap-4 md:grid-cols-3">
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Saldo pendiente (USD)
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums">{fmtUsd(kpis.pendingUsd)}</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Saldo pendiente (VES)
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums">{fmtVes(kpis.pendingVes)}</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="pb-2">
                <CardTitle className="text-xs font-medium text-muted-foreground">
                  Cuentas vencidas
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold tabular-nums text-destructive">
                  {kpis.overdueCount}
                </p>
              </CardContent>
            </Card>
          </div>

          <Card>
            <CardHeader>
              <div className="flex flex-wrap items-center gap-3">
                <Input
                  placeholder="Buscar por cliente, documento o comprobante..."
                  value={arQ}
                  onChange={(e) => setArQ(e.target.value)}
                  className="max-w-xs"
                  aria-label="Buscar cuentas por cobrar"
                />
                <select
                  aria-label="Filtrar por estado"
                  className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                  value={arStatus}
                  onChange={(e) => setArStatus(e.target.value as AccountReceivableStatus | "")}
                >
                  <option value="">Todos los estados</option>
                  <option value="UNPAID">Pendiente</option>
                  <option value="PARTIALLY_PAID">Abonada</option>
                  <option value="PAID">Pagada</option>
                  <option value="CANCELLED">Anulada</option>
                </select>
                <select
                  aria-label="Filtrar por moneda"
                  className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                  value={arCurrency}
                  onChange={(e) => setArCurrency(e.target.value as "USD" | "VES" | "")}
                >
                  <option value="">Todas las monedas</option>
                  <option value="USD">USD</option>
                  <option value="VES">VES</option>
                </select>
                <label className="flex items-center gap-2 text-sm">
                  <input
                    type="checkbox"
                    checked={overdueOnly}
                    onChange={(e) => setOverdueOnly(e.target.checked)}
                  />
                  Solo vencidas
                </label>
              </div>
            </CardHeader>
            <CardContent>
              {loadingAr ? (
                <p className="py-6 text-center text-sm text-muted-foreground">Cargando cuentas...</p>
              ) : accounts.length === 0 ? (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  No se encontraron cuentas por cobrar con esos filtros.
                </p>
              ) : (
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Comprobante</TableHead>
                      <TableHead>Cliente</TableHead>
                      <TableHead>Vencimiento</TableHead>
                      <TableHead>Moneda</TableHead>
                      <TableHead className="text-right">Original</TableHead>
                      <TableHead className="text-right">Pendiente</TableHead>
                      <TableHead>Estado</TableHead>
                      <TableHead className="text-right">Acciones</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {accounts.map((ar) => (
                      <TableRow key={ar.id}>
                        <TableCell className="font-mono text-xs">{ar.receiptNumber}</TableCell>
                        <TableCell>
                          <p className="font-medium">{ar.customerName}</p>
                          {ar.customerDocumentId && (
                            <p className="text-xs text-muted-foreground">{ar.customerDocumentId}</p>
                          )}
                        </TableCell>
                        <TableCell className="text-xs">
                          {ar.dueDate ?? "Sin fecha"}
                        </TableCell>
                        <TableCell>
                          <Badge variant="outline">{ar.currency}</Badge>
                        </TableCell>
                        <TableCell className="text-right tabular-nums">
                          {fmtAmount(ar.currency, ar.originalAmount)}
                        </TableCell>
                        <TableCell className="text-right font-semibold tabular-nums">
                          {fmtAmount(ar.currency, ar.outstandingAmount)}
                        </TableCell>
                        <TableCell>{statusBadge(ar.status, ar.overdue)}</TableCell>
                        <TableCell className="text-right">
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => handleOpenArDetail(ar)}
                          >
                            <Eye className="mr-1 size-3.5" />
                            {ar.status === "UNPAID" || ar.status === "PARTIALLY_PAID"
                              ? "Ver / Abonar"
                              : "Ver"}
                          </Button>
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              )}
            </CardContent>
          </Card>
        </div>
      ) : (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <Input
                placeholder="Buscar cliente por nombre, cédula/RIF o teléfono..."
                value={custQ}
                onChange={(e) => setCustQ(e.target.value)}
                className="max-w-sm"
                aria-label="Buscar clientes"
              />
              <Button onClick={() => openCustomerDialog()}>
                <Plus className="mr-1.5 size-4" />
                Nuevo cliente
              </Button>
            </div>
          </CardHeader>
          <CardContent>
            {loadingCustomers ? (
              <p className="py-6 text-center text-sm text-muted-foreground">Cargando clientes...</p>
            ) : customers.length === 0 ? (
              <p className="py-6 text-center text-sm text-muted-foreground">
                No hay clientes registrados.
              </p>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Nombre</TableHead>
                    <TableHead>Cédula / RIF</TableHead>
                    <TableHead>Teléfono</TableHead>
                    <TableHead>Correo</TableHead>
                    <TableHead>Estado</TableHead>
                    <TableHead className="text-right">Acciones</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {customers.map((c) => (
                    <TableRow key={c.id}>
                      <TableCell className="font-medium">{c.name}</TableCell>
                      <TableCell className="text-xs">{c.documentId ?? "—"}</TableCell>
                      <TableCell className="text-xs">{c.phone ?? "—"}</TableCell>
                      <TableCell className="text-xs">{c.email ?? "—"}</TableCell>
                      <TableCell>
                        {c.active ? (
                          <Badge variant="outline" className="border-emerald-600 text-emerald-700">
                            Activo
                          </Badge>
                        ) : (
                          <Badge variant="destructive">Inactivo</Badge>
                        )}
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1.5">
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => openCustomerDialog(c)}
                          >
                            <Pencil className="mr-1 size-3.5" />
                            Editar
                          </Button>
                          {isAdmin && (
                            <Button
                              size="sm"
                              variant="ghost"
                              onClick={() =>
                                toggleStatusMutation.mutate({ id: c.id, active: !c.active })
                              }
                            >
                              {c.active ? "Desactivar" : "Reactivar"}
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
      )}

      {/* Modal detalle y registro de abono */}
      <Dialog
        open={selectedArId !== null}
        onOpenChange={(open) => !open && setSelectedArId(null)}
      >
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>
              Cuenta por cobrar {selectedArDetail?.receiptNumber ?? ""}
            </DialogTitle>
          </DialogHeader>

          {loadingDetail || !selectedArDetail ? (
            <p className="py-6 text-center text-sm text-muted-foreground">Cargando detalle...</p>
          ) : (
            <div className="space-y-4 text-sm">
              <div className="grid grid-cols-2 gap-3 rounded-md border p-3 text-xs">
                <div>
                  <p className="text-muted-foreground">Cliente</p>
                  <p className="font-semibold">{selectedArDetail.customerName}</p>
                </div>
                <div className="text-right">
                  <p className="text-muted-foreground">Estado</p>
                  <div className="mt-0.5">
                    {statusBadge(selectedArDetail.status, selectedArDetail.overdue)}
                  </div>
                </div>
                <div>
                  <p className="text-muted-foreground">Monto original ({selectedArDetail.currency})</p>
                  <p className="font-medium tabular-nums">
                    {fmtAmount(selectedArDetail.currency, selectedArDetail.originalAmount)}
                  </p>
                </div>
                <div className="text-right">
                  <p className="text-muted-foreground">Saldo pendiente ({selectedArDetail.currency})</p>
                  <p className="text-base font-bold tabular-nums text-primary">
                    {fmtAmount(selectedArDetail.currency, selectedArDetail.outstandingAmount)}
                  </p>
                </div>
              </div>

              {(selectedArDetail.status === "UNPAID" ||
                selectedArDetail.status === "PARTIALLY_PAID") && (
                <div className="space-y-3 rounded-md border bg-muted/30 p-3">
                  <p className="text-xs font-semibold uppercase text-muted-foreground">
                    Registrar abono en {selectedArDetail.currency} (moneda única)
                  </p>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <select
                      aria-label="Método de pago del abono"
                      className="h-9 rounded-md border border-input bg-card px-3 text-sm"
                      value={effectiveMethod?.id ?? ""}
                      onChange={(e) => setPayMethodId(Number(e.target.value))}
                    >
                      {compatibleMethods.map((m) => (
                        <option key={m.id} value={m.id}>
                          {m.name} ({m.currency})
                        </option>
                      ))}
                    </select>
                    <Input
                      placeholder="Referencia (opcional)"
                      value={payRef}
                      onChange={(e) => setPayRef(e.target.value)}
                      maxLength={120}
                      aria-label="Referencia del abono"
                    />
                  </div>
                  <div className="flex gap-2">
                    <Input
                      type="number"
                      step="0.01"
                      placeholder={`Monto en ${selectedArDetail.currency}`}
                      value={payAmount}
                      onChange={(e) => setPayAmount(e.target.value)}
                      aria-label="Monto del abono"
                    />
                    <Button
                      type="button"
                      variant="outline"
                      onClick={() => setPayAmount(String(selectedArDetail.outstandingAmount))}
                    >
                      Liquidar todo
                    </Button>
                    <Button
                      type="button"
                      disabled={registerPayMutation.isPending || !effectiveMethod}
                      onClick={handleSubmitPayment}
                    >
                      {registerPayMutation.isPending ? "Guardando..." : "Registrar abono"}
                    </Button>
                  </div>
                </div>
              )}

              <div>
                <p className="mb-1.5 text-xs font-semibold uppercase text-muted-foreground">
                  Historial de abonos ({selectedArDetail.payments.length})
                </p>
                {selectedArDetail.payments.length === 0 ? (
                  <p className="text-xs text-muted-foreground">Sin abonos registrados aún.</p>
                ) : (
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Fecha</TableHead>
                        <TableHead>Método</TableHead>
                        <TableHead>Ref.</TableHead>
                        <TableHead className="text-right">Monto</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {selectedArDetail.payments.map((p) => (
                        <TableRow key={p.id}>
                          <TableCell className="text-xs">{fmtDate(p.paidAt)}</TableCell>
                          <TableCell className="text-xs">{p.paymentMethodName}</TableCell>
                          <TableCell className="text-xs">{p.reference ?? "—"}</TableCell>
                          <TableCell className="text-right font-medium tabular-nums">
                            {fmtAmount(p.currency, p.amount)}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                )}
              </div>

              <div>
                <p className="mb-1.5 text-xs font-semibold uppercase text-muted-foreground">
                  Ítems de la venta
                </p>
                <div className="space-y-1 rounded border p-2 text-xs">
                  {selectedArDetail.items.map((item) => (
                    <div key={item.id} className="flex justify-between tabular-nums">
                      <span>
                        {item.quantityEntered} {item.unitAbbreviation} × {item.productName}
                      </span>
                      <span>{fmtUsd(item.lineTotal)}</span>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          )}

          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => setSelectedArId(null)}>
              Cerrar
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Modal crear / editar cliente */}
      <Dialog open={custDialogOpen} onOpenChange={setCustDialogOpen}>
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>
              {editingCustomer ? "Editar cliente" : "Nuevo cliente"}
            </DialogTitle>
          </DialogHeader>
          <div className="space-y-3 text-sm">
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="cust-name">
                Nombre o razón social *
              </label>
              <Input
                id="cust-name"
                value={custName}
                onChange={(e) => setCustName(e.target.value)}
                placeholder="Ej. Ferretería Aliada C.A."
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="cust-doc">
                  Cédula / RIF
                </label>
                <Input
                  id="cust-doc"
                  value={custDoc}
                  onChange={(e) => setCustDoc(e.target.value)}
                />
              </div>
              <div>
                <label className="text-xs font-medium text-muted-foreground" htmlFor="cust-phone">
                  Teléfono
                </label>
                <Input
                  id="cust-phone"
                  value={custPhone}
                  onChange={(e) => setCustPhone(e.target.value)}
                />
              </div>
            </div>
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="cust-email">
                Correo electrónico
              </label>
              <Input
                id="cust-email"
                type="email"
                value={custEmail}
                onChange={(e) => setCustEmail(e.target.value)}
              />
            </div>
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="cust-address">
                Dirección
              </label>
              <Input
                id="cust-address"
                value={custAddress}
                onChange={(e) => setCustAddress(e.target.value)}
              />
            </div>
            <div>
              <label className="text-xs font-medium text-muted-foreground" htmlFor="cust-notes">
                Notas
              </label>
              <Input
                id="cust-notes"
                value={custNotes}
                onChange={(e) => setCustNotes(e.target.value)}
              />
            </div>
          </div>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => setCustDialogOpen(false)}>
              Cancelar
            </Button>
            <Button
              type="button"
              disabled={!custName.trim() || saveCustomerMutation.isPending}
              onClick={() =>
                saveCustomerMutation.mutate({
                  ...(editingCustomer ? { id: editingCustomer.id } : {}),
                  name: custName.trim(),
                  documentId: custDoc.trim() || null,
                  phone: custPhone.trim() || null,
                  email: custEmail.trim() || null,
                  address: custAddress.trim() || null,
                  notes: custNotes.trim() || null,
                })
              }
            >
              {saveCustomerMutation.isPending ? "Guardando..." : "Guardar"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}
