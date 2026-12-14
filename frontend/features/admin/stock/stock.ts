export type EntryType = "RECEIVED" | "DAMAGED" | "COUNTED";
export type Numbers = { onHand: number; reserved: number; available: number };

const MAX_RECEIVED = 100_000;

/** The number on hand after saving, or null while the entry cannot be saved. */
export function onHandAfter(type: EntryType, quantity: number | null, onHand: number): number | null {
  if (quantity === null || !Number.isInteger(quantity) || quantity < 0) return null;
  if (type === "COUNTED") return quantity;
  if (quantity === 0) return null;
  if (type === "RECEIVED") return quantity <= MAX_RECEIVED ? onHand + quantity : null;
  return quantity <= onHand ? onHand - quantity : null;
}

export function entryProblem(type: EntryType, quantity: number | null, note: string, onHand: number): string | null {
  if (quantity === null) return "Enter a number.";
  if (onHandAfter(type, quantity, onHand) === null) {
    if (type === "DAMAGED" && quantity > onHand) return `Only ${onHand} on hand.`;
    if (type === "RECEIVED" && quantity > MAX_RECEIVED) return "At most 1,00,000 at a time.";
    return "Enter a number from 1.";
  }
  if (type !== "RECEIVED" && !note.trim()) return "Enter a note, so others know why the number changed.";
  return null;
}

export const shortfall = (n: Numbers) => Math.max(0, n.reserved - n.onHand);

/** After someone else changed the number on hand. */
export const withOnHand = (n: Numbers, onHand: number): Numbers => ({
  onHand, reserved: n.reserved, available: Math.max(0, onHand - n.reserved),
});

export const signed = (change: number) => (change > 0 ? `+${change}` : change < 0 ? `−${-change}` : "0");

export const variantText = (v: { size?: string | null; colour?: string | null }) => [v.size, v.colour].filter(Boolean).join(", ");
