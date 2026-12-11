export type PaymentEntryLike = {
  currency: "USD" | "VES";
  amount: number;
};

/** Converts every payment to USD at the given rate and returns paid, remaining and change (USD). */
export function paymentSummary(totalUsd: number, payments: PaymentEntryLike[], rate: number) {
  const safeRate = rate > 0 ? rate : 1;
  const paid = payments.reduce(
    (acc, p) => acc + (p.currency === "USD" ? p.amount : p.amount / safeRate),
    0,
  );
  const diff = +(paid - totalUsd).toFixed(4);
  const remaining = diff < 0 ? +(-diff).toFixed(2) : 0;
  const change = diff > 0 ? +diff.toFixed(2) : 0;
  return {
    paidUsd: +paid.toFixed(2),
    remainingUsd: remaining <= 0.01 ? 0 : remaining,
    changeUsd: change,
  };
}

/**
 * La oferta en divisas (offer_price_usd) aplica exclusivamente cuando todos los pagos
 * registrados son en USD (o cuando aún no hay pagos y el método seleccionado es USD).
 */
export function isUsdOfferEligible(
  payments: PaymentEntryLike[],
  selectedMethodCurrency: "USD" | "VES" = "USD",
): boolean {
  if (payments.length === 0) {
    return selectedMethodCurrency === "USD";
  }
  return payments.every((p) => p.currency === "USD");
}

export type CartLinePricingInput = {
  salePrice: number;
  offerPriceUsd: number | null;
  conversionFactor: number;
  quantity: number;
  negotiatedUnitPriceUsd?: number | null;
  usdOfferEligible: boolean;
};

export type CartLinePricingResult = {
  catalogUnitPrice: number;
  effectiveUnitPrice: number;
  offerApplied: boolean;
  lineTotal: number;
};

export function resolveCartLinePricing(input: CartLinePricingInput): CartLinePricingResult {
  const factor = input.conversionFactor > 0 ? input.conversionFactor : 1;
  const useOffer =
    input.usdOfferEligible &&
    input.offerPriceUsd !== null &&
    input.offerPriceUsd > 0 &&
    (input.negotiatedUnitPriceUsd === undefined || input.negotiatedUnitPriceUsd === null);

  const basePriceUsd = useOffer ? (input.offerPriceUsd as number) : input.salePrice;
  const catalogUnitPrice = +(basePriceUsd * factor).toFixed(4);
  const hasNegotiated =
    input.negotiatedUnitPriceUsd !== undefined &&
    input.negotiatedUnitPriceUsd !== null &&
    input.negotiatedUnitPriceUsd > 0;
  const effectiveUnitPrice = hasNegotiated
    ? +(input.negotiatedUnitPriceUsd as number).toFixed(4)
    : catalogUnitPrice;
  const lineTotal = +(effectiveUnitPrice * input.quantity).toFixed(4);

  return {
    catalogUnitPrice,
    effectiveUnitPrice,
    offerApplied: useOffer && !hasNegotiated,
    lineTotal,
  };
}
