import { describe, expect, it } from "vitest";
import { paymentSummary } from "@/lib/payments";
import { salePrice } from "@/lib/store";

describe("pago mixto", () => {
  it("combina USD y VES y calcula el saldo restante", () => {
    const r = paymentSummary(30, [{ method: "Efectivo USD", amount: 10, currency: "USD" }, { method: "Pago Móvil VES", amount: 2000, currency: "VES" }], 200);
    expect(r.paidUsd).toBe(20);
    expect(r.remainingUsd).toBe(10);
    expect(r.changeUsd).toBe(0);
  });
  it("calcula el vuelto cuando se paga de más", () => {
    expect(paymentSummary(18.5, [{ method: "Efectivo USD", amount: 20, currency: "USD" }], 200).changeUsd).toBe(1.5);
  });
});

describe("precio de venta", () => {
  it("aplica el margen sobre el costo", () => {
    expect(salePrice({ cost: 10, margin: 30 })).toBe(13);
  });
});
