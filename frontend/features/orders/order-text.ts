import type { Schemas } from "@/lib/api/client";

type Order = Schemas["Order"];

export function paymentText(o: Pick<Order, "paymentMethod" | "paymentStatus">): string {
  const method = { ONLINE: "Online", COD: "Cash on delivery", DIRECT: "Paid directly to the shop" }[o.paymentMethod];
  const status = {
    PENDING: o.paymentMethod === "COD" ? "to be paid to the courier" : "not paid yet",
    PAID: "paid",
    NOT_COMPLETED: "not completed",
    COLLECTED: "paid to the courier",
    RECEIVED: "paid to the courier",
    NOT_COLLECTED: "nothing was paid",
  }[o.paymentStatus];
  return `${method}: ${status}`;
}

export function cancelText(reason: Order["cancelReason"]): string | null {
  if (!reason) return null;
  return {
    BY_CUSTOMER: "You cancelled this order.",
    BY_ADMIN: "The shop cancelled this order.",
    EXPIRED: "This order was cancelled because the time limit was over.",
    REPLACED: "You placed a new order instead of this one.",
  }[reason];
}

/** "Shirt" for one piece, otherwise with the number of pieces. */
export const itemsText = (o: { firstItemName: string; itemCount: number }) =>
  o.itemCount > 1 ? `${o.firstItemName} · ${o.itemCount} items` : o.firstItemName;

/** Whole minutes, rounded up, so the customer never sees 0 while there is time left. */
export function minutesLeft(expiresAt: string | null | undefined, now: number): number {
  if (!expiresAt) return 0;
  return Math.max(0, Math.ceil((new Date(expiresAt).getTime() - now) / 60_000));
}

export type Result = "confirmed" | "received" | "checking" | "failed" | "cancelled";

/** What the customer sees after paying or placing the order. */
export function resultOf(o: Pick<Order, "status" | "paymentStatus">): Result {
  if (o.status === "CANCELLED") return "cancelled";
  if (o.status === "AWAITING_CONFIRMATION") return "received";
  if (o.status === "AWAITING_PAYMENT") return o.paymentStatus === "NOT_COMPLETED" ? "failed" : "checking";
  return "confirmed";
}
