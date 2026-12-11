import { describe, expect, it } from "vitest";
import {
  isUsdOfferEligible,
  paymentSummary,
  resolveCartLinePricing,
} from "@/lib/payments";
import { salePrice } from "@/lib/store";

describe("pago mixto", () => {
  it("combina USD y VES y calcula el saldo restante", () => {
    const r = paymentSummary(
      30,
      [
        { amount: 10, currency: "USD" },
        { amount: 2000, currency: "VES" },
      ],
      200,
    );
    expect(r.paidUsd).toBe(20);
    expect(r.remainingUsd).toBe(10);
    expect(r.changeUsd).toBe(0);
  });

  it("calcula el vuelto cuando se paga de más", () => {
    expect(
      paymentSummary(18.5, [{ amount: 20, currency: "USD" }], 200).changeUsd,
    ).toBe(1.5);
  });
});

describe("oferta en divisas 100% USD", () => {
  it("aplica offerPriceUsd solo cuando todos los pagos son en USD", () => {
    expect(isUsdOfferEligible([], "USD")).toBe(true);
    expect(isUsdOfferEligible([], "VES")).toBe(false);
    expect(
      isUsdOfferEligible([{ currency: "USD", amount: 15 }], "VES"),
    ).toBe(true);
    expect(
      isUsdOfferEligible(
        [
          { currency: "USD", amount: 10 },
          { currency: "VES", amount: 400 },
        ],
        "USD",
      ),
    ).toBe(false);
  });

  it("recalcula el precio de línea entre oferta 100% USD, precio regular y precio negociado", () => {
    const offerLine = resolveCartLinePricing({
      salePrice: 16.9,
      offerPriceUsd: 15,
      conversionFactor: 1,
      quantity: 2,
      usdOfferEligible: true,
    });
    expect(offerLine.offerApplied).toBe(true);
    expect(offerLine.effectiveUnitPrice).toBe(15);
    expect(offerLine.lineTotal).toBe(30);

    const mixedLine = resolveCartLinePricing({
      salePrice: 16.9,
      offerPriceUsd: 15,
      conversionFactor: 1,
      quantity: 2,
      usdOfferEligible: false,
    });
    expect(mixedLine.offerApplied).toBe(false);
    expect(mixedLine.effectiveUnitPrice).toBe(16.9);
    expect(mixedLine.lineTotal).toBe(33.8);

    const adminNegotiated = resolveCartLinePricing({
      salePrice: 16.9,
      offerPriceUsd: 15,
      conversionFactor: 1,
      quantity: 2,
      negotiatedUnitPriceUsd: 14,
      usdOfferEligible: true,
    });
    expect(adminNegotiated.offerApplied).toBe(false);
    expect(adminNegotiated.effectiveUnitPrice).toBe(14);
    expect(adminNegotiated.lineTotal).toBe(28);
  });
});

describe("precio de venta", () => {
  it("aplica el margen sobre el costo", () => {
    expect(salePrice({ cost: 10, margin: 30 })).toBe(13);
  });
});
