import type { AdminOrder, Attention } from "./useAdminOrders";

export const ATTENTION: { key: Attention; label: string }[] = [
  { key: "CONFIRM_COD", label: "Confirm COD" },
  { key: "TO_PACK", label: "To pack" },
  { key: "TO_SHIP", label: "To ship" },
  { key: "NOT_DELIVERED", label: "Not delivered" },
  { key: "REFUND", label: "Refunds" },
  { key: "RETURN", label: "Returns" },
  { key: "MESSAGE_FAILED", label: "Failed messages" },
];

export const attentionLabel = (a: Attention) => ATTENTION.find((x) => x.key === a)?.label ?? a;

export const methodText = (m: AdminOrder["paymentMethod"]) =>
  ({ ONLINE: "Online", COD: "Cash on delivery", DIRECT: "Direct" })[m];

export const sourceText = (s: AdminOrder["source"]) =>
  ({ WEBSITE: "Website", WHATSAPP: "WhatsApp", PHONE: "Phone", OTHER: "Other" })[s];

export const paymentStatusText = (s: AdminOrder["payments"][number]["status"]) =>
  ({
    PENDING: "Pending",
    PAID: "Paid",
    NOT_COMPLETED: "Not completed",
    COLLECTED: "Collected by the courier",
    RECEIVED: "Received from the courier",
    NOT_COLLECTED: "Not collected",
  })[s];

export const parcelText = (s: AdminOrder["shipments"][number]["status"]) =>
  ({
    BOOKED: "Booked",
    PICKED_UP: "Picked up",
    ATTEMPT_FAILED: "Delivery attempt failed",
    DELIVERED: "Delivered",
    RETURNED: "Came back",
    LOST: "Lost",
    CANCELLED: "Cancelled",
  })[s];

export const refundReasonText = (r: AdminOrder["refunds"][number]["reason"]) =>
  ({
    CANCELLED: "Order cancelled",
    LATE_PAYMENT: "Paid too late",
    DUPLICATE_PAYMENT: "Paid twice",
    RETURN: "Return",
    FAILED_DELIVERY: "Not delivered",
  })[r];

export const refundStatusText = (s: AdminOrder["refunds"][number]["status"]) =>
  ({ REQUESTED: "Waiting for a transfer", PROCESSING: "Being sent", SENT: "Sent", FAILED: "Failed" })[s];

export const cancelReasonText = (r: NonNullable<AdminOrder["cancelReason"]>) =>
  ({
    BY_CUSTOMER: "Cancelled by the customer",
    BY_ADMIN: "Cancelled by the shop",
    EXPIRED: "Cancelled when the time limit was over",
    REPLACED: "Replaced by a newer order of the customer",
  })[r];

export type Correction = { label: string; toStatus: AdminOrder["status"]; needsDate: boolean };

/** The corrections the order action table allows from each status. */
export function corrections(status: AdminOrder["status"]): Correction[] {
  switch (status) {
    case "SHIPPED":
      return [{ label: "Not picked up after all: back to packed", toStatus: "PACKED", needsDate: false }];
    case "DELIVERED":
      return [
        { label: "Change the delivery date", toStatus: "DELIVERED", needsDate: true },
        { label: "Not delivered after all: back to shipped", toStatus: "SHIPPED", needsDate: false },
      ];
    case "NOT_DELIVERED":
      return [{ label: "Still on its way: back to shipped", toStatus: "SHIPPED", needsDate: false }];
    default:
      return [];
  }
}

const indiaDate = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit" });
const indiaTime = new Intl.DateTimeFormat("en-GB", { timeZone: "Asia/Kolkata", hour: "2-digit", minute: "2-digit", hourCycle: "h23" });

/** yyyy-MM-dd as the calendar shows it in India. */
export const indiaDay = (at: Date) => indiaDate.format(at);

/** The value of a date and time field for this moment in India: yyyy-MM-ddTHH:mm. */
export const indiaDateTimeValue = (at: Date) => `${indiaDay(at)}T${indiaTime.format(at)}`;

/** A date and time field's value, read as India time, as an ISO instant. */
export const instantFromIndia = (value: string) => new Date(`${value}:00+05:30`).toISOString();

/** An amount typed in rupees, such as 849 or 849.50, in paise; null if it is not a positive amount with at most 2 decimals. */
export function paiseFromRupees(text: string): number | null {
  const t = text.trim().replace(/,/g, "");
  if (!/^\d+(\.\d{1,2})?$/.test(t)) return null;
  const [whole, fraction = ""] = t.split(".");
  const paise = Number(whole) * 100 + Number(fraction.padEnd(2, "0"));
  return paise > 0 ? paise : null;
}

/** Paise as rupees for a form field: 84900 as "849", 84950 as "849.50". */
export const rupeesValue = (paise: number) =>
  paise % 100 === 0 ? String(paise / 100) : `${Math.floor(paise / 100)}.${String(paise % 100).padStart(2, "0")}`;

export const returnReasonText = (r: AdminOrder["returnPolicy"]["reasons"][number]) =>
  ({ DEFECTIVE: "Defective", DAMAGED: "Damaged", WRONG_ITEM: "Wrong item" })[r];

export const returnStatusText = (s: AdminOrder["returns"][number]["status"]) =>
  ({ RECORDED: "Recorded", APPROVED: "Approved", RECEIVED: "Items received", ACCEPTED: "Accepted", REJECTED: "Rejected" })[s];

/** Pieces of each order item still free to return: bought minus returns that were not rejected. */
export function leftToReturn(o: Pick<AdminOrder, "items" | "returns">): Record<string, number> {
  const left: Record<string, number> = Object.fromEntries(o.items.map((i) => [i.id, i.quantity]));
  for (const r of o.returns) {
    if (r.status === "REJECTED") continue;
    for (const l of r.items) left[l.orderItemId] = (left[l.orderItemId] ?? 0) - l.quantity;
  }
  return left;
}

/** The days a return can have been reported on: from delivery to the policy's last day, but not after today. */
export function reportedRange(deliveredOn: string, days: number, today: string): { min: string; max: string } {
  const last = new Date(`${deliveredOn}T12:00:00Z`);
  last.setUTCDate(last.getUTCDate() + days);
  const lastDay = last.toISOString().slice(0, 10);
  return { min: deliveredOn, max: lastDay < today ? lastDay : today };
}
