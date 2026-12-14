import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { SaleReceiptDialog } from "@/components/app/SaleReceiptDialog";
import { buildThermalReceipt58mmHtml } from "@/lib/print-receipt";
import type { SaleDetailDto } from "@/services/api";

function makeSale(overrides: Partial<SaleDetailDto> = {}): SaleDetailDto {
  return {
    id: 1,
    receiptNumber: "VTA-000042",
    saleDate: "2026-12-14",
    registeredAt: "2026-12-14T10:15:00Z",
    currency: "MIXED",
    exchangeRateValue: 60.0,
    totalOriginalAmount: 25.0,
    totalAmountUsd: 25.0,
    totalVes: 1500.0,
    paidUsd: 26.0,
    changeUsd: 1.0,
    changeVes: 60.0,
    paymentCondition: "CASH",
    saleStatus: "CONFIRMED",
    customerId: null,
    customerName: null,
    dueDate: null,
    createdByUsername: "admin",
    createdByFullName: "Administrador V&M",
    cancelledAt: null,
    cancellationReason: null,
    items: [
      {
        id: 10,
        productId: 101,
        productCode: "PINT-01",
        productName: "Pintura Caucho Mate Blanco Galón 4L",
        productUnitId: null,
        unitName: "Galón",
        unitAbbreviation: "GAL",
        quantityEntered: 2,
        conversionFactorSnapshot: 1,
        quantityBase: 2,
        catalogUnitPrice: 14.0,
        negotiatedUnitPrice: 12.5,
        effectiveUnitPrice: 12.5,
        offerApplied: false,
        authorizedByUsername: "admin",
        historicalUnitCostBaseUsd: 9.0,
        effectiveMarkupPct: 38.89,
        lineTotal: 25.0,
      },
    ],
    payments: [
      {
        id: 20,
        paymentMethodId: 1,
        paymentMethodName: "Efectivo USD",
        currency: "USD",
        amount: 20.0,
        exchangeRateValue: 60.0,
        amountReferenceUsd: 20.0,
        paidAt: "2026-12-14T10:15:00Z",
        reference: null,
      },
      {
        id: 21,
        paymentMethodId: 5,
        paymentMethodName: "Transferencia VES",
        currency: "VES",
        amount: 360.0,
        exchangeRateValue: 60.0,
        amountReferenceUsd: 6.0,
        paidAt: "2026-12-14T10:15:00Z",
        reference: "REF-8899",
      },
    ],
    ...overrides,
  };
}

describe("Ticket térmico 58 mm (YHD-58C)", () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it("genera HTML autónomo de 58 mm con @page, ítems en 2 líneas, pagos mixtos y vuelto", () => {
    const html = buildThermalReceipt58mmHtml(makeSale(), "http://localhost:3000");

    expect(html).toContain("size: 58mm auto;");
    expect(html).toContain("margin: 0mm;");
    expect(html).toContain("width: 46mm;");
    expect(html).toContain("max-width: 46mm;");
    expect(html).toContain("padding: 2mm 4mm 6mm 1mm;");
    expect(html).toContain("height: auto !important;");
    expect(html).toContain("break-inside: avoid;");
    expect(html).toContain("page-break-inside: avoid;");
    expect(html).toContain("color: #000000 !important;");
    expect(html).toContain("border-color: #000000 !important;");
    expect(html).toContain("border-bottom: 1px dashed #000000 !important;");
    expect(html).toContain("font-size: 10px;");
    expect(html).toContain("font-size: 9.5px;");
    expect(html).toContain("font-weight: 700 !important;");
    expect(html).toContain("font-weight: 900 !important;");
    expect(html).toContain("-webkit-font-smoothing: none;");
    expect(html).toContain("text-rendering: geometricPrecision;");
    expect(html).toContain("filter: grayscale(100%) contrast(250%);");
    expect(html).not.toContain("Total Bs.</span><span class=\"nowrap\">Bs.");
    expect(html).toContain("http://localhost:3000/logo-vm.png");
    expect(html).toContain("Ferretería V&amp;M");
    expect(html).toContain("Construimos tus sueños");
    expect(html).toContain("COMPROBANTE INTERNO (NO FISCAL)");
    expect(html).toContain("VTA-000042");
    expect(html).toContain("Pintura Caucho Mate Blanco Galón 4L");
    expect(html).toContain("PINT-01 · Precio autorizado");
    expect(html).toContain("2 GAL ×");
    expect(html).toContain("Transferencia VES (Ref: REF-8899)");
    expect(html).toContain("Vuelto");
  });

  it("escapa HTML dinámico y renderiza estados de crédito y anulación", () => {
    const creditHtml = buildThermalReceipt58mmHtml(
      makeSale({
        paymentCondition: "CREDIT",
        currency: "USD",
        customerName: 'Ferretería <"El Sol"> & Cía',
        dueDate: "2026-12-28",
        payments: [],
        changeUsd: 0,
        changeVes: 0,
      }),
    );

    expect(creditHtml).toContain("Ferretería &lt;&quot;El Sol&quot;&gt; &amp; Cía");
    expect(creditHtml).toContain("2026-12-28");
    expect(creditHtml).toContain("Saldo pendiente en Cuentas por Cobrar (USD)");

    const cancelledHtml = buildThermalReceipt58mmHtml(
      makeSale({
        saleStatus: "CANCELLED",
        cancellationReason: "<script>alert(1)</script> Error de cobro",
      }),
    );

    expect(cancelledHtml).toContain("VENTA ANULADA");
    expect(cancelledHtml).not.toContain("<script>alert(1)</script>");
    expect(cancelledHtml).toContain("&lt;script&gt;alert(1)&lt;/script&gt; Error de cobro");
  });

  it("imprime mediante iframe aislado al pulsar Imprimir en SaleReceiptDialog", async () => {
    const printSpy = vi.fn();
    const originalCreateElement = document.createElement.bind(document);
    let createdIframe: HTMLIFrameElement | null = null;

    vi.spyOn(document, "createElement").mockImplementation((tagName: string) => {
      const el = originalCreateElement(tagName);
      if (tagName.toLowerCase() === "iframe") {
        createdIframe = el as HTMLIFrameElement;
        Object.defineProperty(createdIframe, "contentWindow", {
          configurable: true,
          value: {
            focus: vi.fn(),
            print: printSpy,
            close: vi.fn(),
            addEventListener: vi.fn(),
          },
        });
      }
      return el;
    });

    render(
      <SaleReceiptDialog
        sale={makeSale()}
        open={true}
        onOpenChange={() => {}}
      />,
    );

    expect(screen.getByText("Formato térmico 58 mm")).toBeInTheDocument();
    expect(screen.getByText("Pintura Caucho Mate Blanco Galón 4L")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: /Imprimir/i }));

    await waitFor(() => {
      expect(printSpy).toHaveBeenCalledTimes(1);
    });
    expect(createdIframe).not.toBeNull();
    expect(createdIframe!.srcdoc).toContain("size: 58mm auto;");
    (createdIframe as HTMLIFrameElement | null)?.remove();
  });
});
