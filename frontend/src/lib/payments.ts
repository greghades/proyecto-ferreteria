import type { Payment } from "./store";

/** Converts every payment to USD at the given rate and returns paid, remaining and change (USD). */
export function paymentSummary(totalUsd: number, payments: Payment[], rate: number) {
  const paid = payments.reduce((a, p) => a + (p.currency === "USD" ? p.amount : p.amount / rate), 0);
  const diff = +(paid - totalUsd).toFixed(2);
  return { paidUsd: +paid.toFixed(2), remainingUsd: diff < 0 ? -diff : 0, changeUsd: diff > 0 ? diff : 0 };
}
