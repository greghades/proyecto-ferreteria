import type { SaleDetailDto } from "@/services/api";
import { fmtDate, fmtUsd, fmtVes } from "@/lib/store";

export function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function buildThermalReceipt58mmHtml(
  sale: SaleDetailDto,
  origin?: string,
): string {
  const baseOrigin =
    origin ?? (typeof window !== "undefined" ? window.location.origin : "");
  const logoUrl = `${baseOrigin}/logo-vm.png`;
  const conditionLabel = sale.paymentCondition === "CREDIT" ? "Crédito" : "Contado";
  const statusLabel = sale.saleStatus === "CANCELLED" ? "ANULADA" : "CONFIRMADA";

  const itemsHtml = sale.items
    .map((item) => {
      const tags = [
        item.productCode,
        item.offerApplied ? "Oferta USD" : null,
        item.negotiatedUnitPrice !== null ? "Precio autorizado" : null,
      ]
        .filter(Boolean)
        .map((t) => escapeHtml(String(t)))
        .join(" · ");

      return `
        <div class="item">
          <div class="item-name">${escapeHtml(item.productName)}</div>
          ${tags ? `<div class="item-tags">${tags}</div>` : ""}
          <div class="row item-calc">
            <span class="wrap">${escapeHtml(String(item.quantityEntered))} ${escapeHtml(item.unitAbbreviation)} × ${escapeHtml(fmtUsd(item.effectiveUnitPrice))}</span>
            <strong class="nowrap">${escapeHtml(fmtUsd(item.lineTotal))}</strong>
          </div>
        </div>
      `;
    })
    .join("");

  const paymentsHtml =
    sale.paymentCondition === "CREDIT" && sale.payments.length === 0
      ? `<div class="credit-note">Venta a crédito · Saldo pendiente en Cuentas por Cobrar (${escapeHtml(sale.currency)})</div>`
      : `
        <div class="section-title">PAGOS RECIBIDOS</div>
        ${sale.payments
          .map((p) => {
            const label = p.reference
              ? `${p.paymentMethodName} (Ref: ${p.reference})`
              : p.paymentMethodName;
            const amount = p.currency === "USD" ? fmtUsd(p.amount) : fmtVes(p.amount);
            return `
              <div class="row">
                <span class="wrap">${escapeHtml(label)}</span>
                <span class="nowrap">${escapeHtml(amount)}</span>
              </div>
            `;
          })
          .join("")}
        ${
          sale.changeUsd > 0
            ? `
              <div class="row bold change-row">
                <span>Vuelto</span>
                <span>${escapeHtml(fmtUsd(sale.changeUsd))} · ${escapeHtml(fmtVes(sale.changeVes))}</span>
              </div>
            `
            : ""
        }
      `;

  const cancellationHtml =
    sale.saleStatus === "CANCELLED"
      ? `
        <div class="cancel-box">
          <strong>VENTA ANULADA</strong>
          ${
            sale.cancellationReason
              ? `<div>Motivo: ${escapeHtml(sale.cancellationReason)}</div>`
              : ""
          }
        </div>
      `
      : "";

  return `<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <title>Ticket ${escapeHtml(sale.receiptNumber)}</title>
  <style>
    @page {
      size: 58mm auto;
      margin: 0mm;
    }
    * {
      box-sizing: border-box;
      color: #000000 !important;
      border-color: #000000 !important;
      -webkit-font-smoothing: none;
      text-rendering: geometricPrecision;
    }
    html, body {
      width: 48mm !important;
      max-width: 48mm !important;
      height: auto !important;
      min-height: auto !important;
      overflow: visible !important;
      margin: 0 !important;
      padding: 0 !important;
      background: #ffffff !important;
      color: #000000 !important;
      -webkit-print-color-adjust: exact;
      print-color-adjust: exact;
    }
    body {
      font-family: 'Courier New', Consolas, monospace;
      font-size: 10px;
      font-weight: 700 !important;
      line-height: 1.2;
    }
    .receipt-sheet {
      width: 46mm;
      max-width: 46mm;
      box-sizing: border-box;
      padding: 2mm 4mm 6mm 1mm;
      background: #ffffff;
      color: #000000 !important;
      font-family: 'Courier New', Consolas, monospace;
      font-size: 10px;
      font-weight: 700 !important;
      break-inside: avoid;
      page-break-inside: avoid;
    }
    .center {
      text-align: center;
    }
    .logo {
      display: block;
      margin: 0 auto 3px auto;
      max-height: 32px;
      width: auto;
      filter: grayscale(100%) contrast(250%);
    }
    .brand {
      font-size: 12px;
      font-weight: 900 !important;
    }
    .slogan {
      font-size: 9.5px;
      font-style: italic;
      font-weight: 700 !important;
    }
    .doc-badge {
      display: inline-block;
      margin-top: 3px;
      padding: 1px 3px;
      border: 1px solid #000000 !important;
      font-size: 9px;
      font-weight: 900 !important;
    }
    .divider {
      width: 100%;
      height: 0;
      border-bottom: 1px dashed #000000 !important;
      margin: 4px 0;
    }
    .row {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 4px;
    }
    .wrap {
      min-width: 0;
      overflow-wrap: break-word;
      word-break: break-word;
    }
    .nowrap {
      flex-shrink: 0;
      white-space: nowrap;
    }
    .bold, strong {
      font-weight: 900 !important;
    }
    .meta-row {
      font-size: 9.5px;
      margin-bottom: 1.5px;
    }
    .section-title {
      font-size: 10px;
      font-weight: 900 !important;
      margin-bottom: 2px;
    }
    .item {
      margin-bottom: 4px;
      break-inside: avoid;
      page-break-inside: avoid;
    }
    .receipt-section {
      break-inside: avoid;
      page-break-inside: avoid;
    }
    .item-name {
      font-size: 10px;
      font-weight: 900 !important;
      overflow-wrap: break-word;
      word-break: break-word;
    }
    .item-tags {
      font-size: 9px;
      font-weight: 700 !important;
    }
    .item-calc {
      font-size: 9.5px;
      font-weight: 700 !important;
    }
    .total-usd {
      font-size: 12px;
      font-weight: 900 !important;
    }
    .total-ves {
      font-size: 10.5px;
      font-weight: 900 !important;
    }
    .change-row {
      margin-top: 2px;
      font-size: 9.5px;
      font-weight: 900 !important;
    }
    .credit-note {
      font-weight: 900 !important;
      font-size: 9.5px;
    }
    .cancel-box {
      border: 1px solid #000000 !important;
      padding: 3px;
      margin: 4px 0;
      font-size: 9.5px;
      font-weight: 700 !important;
      break-inside: avoid;
      page-break-inside: avoid;
    }
    .footer {
      margin-top: 4px;
      text-align: center;
      font-size: 9.5px;
      font-weight: 700 !important;
    }
  </style>
</head>
<body>
  <div class="receipt-sheet">
  <div class="center">
    <img class="logo" src="${escapeHtml(logoUrl)}" alt="Ferretería V&amp;M" onerror="this.style.display='none'" />
    <div class="brand">Ferretería V&amp;M</div>
    <div class="slogan">Construimos tus sueños</div>
    <div class="doc-badge">COMPROBANTE INTERNO (NO FISCAL)</div>
  </div>

  <div class="divider"></div>

  <div class="row meta-row"><span class="wrap">Nro.:</span><strong class="nowrap">${escapeHtml(sale.receiptNumber)}</strong></div>
  <div class="row meta-row"><span class="wrap">Fecha:</span><span class="nowrap">${escapeHtml(fmtDate(sale.registeredAt))}</span></div>
  <div class="row meta-row"><span class="wrap">Cajero:</span><span class="wrap" style="text-align:right">${escapeHtml(sale.createdByFullName)}</span></div>
  <div class="row meta-row"><span class="wrap">Tasa BCV:</span><span class="nowrap">${escapeHtml(fmtVes(sale.exchangeRateValue).replace(/^Bs\.\s*/i, ""))} Bs.</span></div>
  <div class="row meta-row"><span class="wrap">Condición:</span><span class="nowrap">${escapeHtml(conditionLabel)} · ${escapeHtml(sale.currency)}</span></div>
  <div class="row meta-row"><span class="wrap">Estado:</span><strong class="nowrap">${escapeHtml(statusLabel)}</strong></div>
  ${
    sale.customerName
      ? `<div class="row meta-row"><span class="wrap">Cliente:</span><span class="wrap" style="text-align:right">${escapeHtml(sale.customerName)}</span></div>`
      : ""
  }
  ${
    sale.dueDate
      ? `<div class="row meta-row"><span class="wrap">Vence:</span><span class="nowrap">${escapeHtml(sale.dueDate)}</span></div>`
      : ""
  }

  ${cancellationHtml}

  <div class="divider"></div>
  <div class="section-title">DETALLE</div>
  ${itemsHtml}

  <div class="divider"></div>
  <div class="receipt-section">
    <div class="row total-usd"><span class="wrap">Total USD</span><span class="nowrap">${escapeHtml(fmtUsd(sale.totalAmountUsd))}</span></div>
    <div class="row total-ves"><span class="wrap">Total Bs.</span><span class="nowrap">${escapeHtml(fmtVes(sale.totalVes).replace(/^Bs\.\s*/i, ""))}</span></div>
  </div>

  <div class="divider"></div>
  <div class="receipt-section">
    ${paymentsHtml}
  </div>

  <div class="divider"></div>
  <div class="footer">¡Gracias por su compra!<br />Ferretería V&amp;M</div>
  </div>
</body>
</html>`;
}

function waitForImages(doc: Document, timeoutMs = 400): Promise<void> {
  const images = Array.from(doc.images);
  if (images.length === 0) return Promise.resolve();

  return new Promise((resolve) => {
    let settled = false;
    const done = () => {
      if (!settled) {
        settled = true;
        resolve();
      }
    };
    const timer = window.setTimeout(done, timeoutMs);
    let pending = images.length;
    const onCheck = () => {
      pending -= 1;
      if (pending <= 0) {
        window.clearTimeout(timer);
        done();
      }
    };
    for (const img of images) {
      if (img.complete) {
        onCheck();
      } else {
        img.addEventListener("load", onCheck, { once: true });
        img.addEventListener("error", onCheck, { once: true });
      }
    }
  });
}

export async function printThermalReceipt58mm(sale: SaleDetailDto): Promise<void> {
  const html = buildThermalReceipt58mmHtml(sale);
  const iframe = document.createElement("iframe");
  iframe.setAttribute("aria-hidden", "true");
  iframe.style.position = "fixed";
  iframe.style.right = "0";
  iframe.style.bottom = "0";
  iframe.style.width = "0";
  iframe.style.height = "0";
  iframe.style.border = "0";
  iframe.style.opacity = "0";
  iframe.style.pointerEvents = "none";

  document.body.appendChild(iframe);

  const cleanup = () => {
    if (iframe.parentNode) {
      iframe.parentNode.removeChild(iframe);
    }
  };

  try {
    await new Promise<void>((resolve) => {
      let resolved = false;
      const finishLoad = () => {
        if (!resolved) {
          resolved = true;
          resolve();
        }
      };
      iframe.addEventListener("load", finishLoad, { once: true });
      iframe.srcdoc = html;
      window.setTimeout(finishLoad, 150);
    });

    const win = iframe.contentWindow;
    const doc = iframe.contentDocument;
    if (doc) {
      await waitForImages(doc, 400);
    }
    if (win) {
      win.addEventListener("afterprint", cleanup, { once: true });
      win.focus();
      win.print();
    }
  } finally {
    window.setTimeout(cleanup, 2000);
  }
}
