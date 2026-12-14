import { formatRupees } from "@/lib/format";

export type Field = { key: string; label: string; hint?: string; unit?: string; long?: boolean };

export const GROUPS: { title: string; fields: Field[] }[] = [
  {
    title: "Shop",
    fields: [
      { key: "notification.shop-name", label: "Shop name" },
      { key: "notification.shop-email", label: "Email for customers" },
      { key: "notification.shop-phone", label: "Phone for customers" },
      { key: "notification.shop-address", label: "Address" },
    ],
  },
  {
    title: "Delivery",
    fields: [
      { key: "delivery.charge-paise", label: "Delivery charge", unit: "₹" },
      { key: "delivery.free-from-paise", label: "Free delivery from", unit: "₹", hint: "Total of the items, without the delivery charge" },
    ],
  },
  {
    title: "Payment",
    fields: [
      { key: "payments.online-enabled", label: "Online payment" },
      { key: "payments.cod-enabled", label: "Cash on delivery" },
      { key: "payments.cod-max-paise", label: "Cash on delivery up to", unit: "₹", hint: "Total of the order" },
    ],
  },
  {
    title: "Orders",
    fields: [
      { key: "orders.unpaid-hold-minutes", label: "Keep unpaid online orders for", unit: "minutes", hint: "Then the items go back into stock" },
      { key: "orders.cod-confirm-hours", label: "Confirm cash on delivery orders within", unit: "hours", hint: "Then they are cancelled" },
    ],
  },
  {
    title: "Returns",
    fields: [
      { key: "orders.returns-accepted", label: "Accept returns" },
      { key: "orders.return-days", label: "Return period", unit: "days", hint: "After delivery. New orders only; older orders keep theirs" },
      { key: "orders.return-reasons", label: "Accepted reasons" },
      { key: "orders.return-policy-text", label: "Return policy", long: true },
    ],
  },
  {
    title: "Back in stock",
    fields: [
      { key: "notification.back-in-stock-wait-minutes", label: "Wait before telling customers", unit: "minutes" },
      { key: "notification.alert-expiry-days", label: "Customers wait at most", unit: "days" },
    ],
  },
];

const REASONS: Record<string, string> = { DEFECTIVE: "Defective", DAMAGED: "Damaged", WRONG_ITEM: "Wrong item" };
export const reasonText = (reason: string) => REASONS[reason] ?? reason;

const isMoney = (key: string) => key.endsWith("-paise");

/** The admin works in rupees, the shop in paise. */
export function toInput(key: string, value: string): string {
  if (!isMoney(key)) return value;
  const paise = Number(value);
  return paise % 100 === 0 ? String(paise / 100) : (paise / 100).toFixed(2);
}

/** What is sent, or null if it is not a number. */
export function fromInput(key: string, text: string): string | null {
  if (!isMoney(key)) return text.trim();
  const t = text.trim().replace(/,/g, "");
  if (!/^\d+(\.\d{1,2})?$/.test(t)) return null;
  return String(Math.round(Number(t) * 100));
}

export function limitText(key: string, min?: number | null, max?: number | null): string | null {
  if (min == null || max == null) return null;
  const text = (n: number) => (isMoney(key) ? formatRupees(n) : n.toLocaleString("en-IN"));
  return `${text(min)} to ${text(max)}`;
}

/** Pasted from anywhere: one per line, or separated by commas, semicolons or spaces. */
export function parsePinCodes(text: string): { pinCodes: string[]; wrong: string[] } {
  const parts = [...new Set(text.split(/[\s,;]+/).filter(Boolean))];
  const isPin = (p: string) => /^[1-9]\d{5}$/.test(p);
  return { pinCodes: parts.filter(isPin), wrong: parts.filter((p) => !isPin(p)) };
}

const PIN = "delivery.pin.";

export function changeLabel(key: string): string {
  if (key.startsWith(PIN)) return `PIN code ${key.slice(PIN.length)}`;
  return GROUPS.flatMap((g) => g.fields).find((f) => f.key === key)?.label ?? key;
}

export function changeValue(key: string, value?: string | null): string {
  if (value == null) return "—";
  if (key.startsWith(PIN)) return value.replace(/^active/, "On").replace(/^inactive/, "Off");
  if (value === "true") return "On";
  if (value === "false") return "Off";
  if (isMoney(key)) return formatRupees(Number(value));
  if (key === "orders.return-reasons") return value.split(",").map(reasonText).join(", ");
  return value;
}
