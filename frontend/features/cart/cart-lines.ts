import type { Cart, CartItem } from "@/lib/types";

export type Line = { variantId: string; quantity: number };

export const MAX_ITEMS = 50;
export const MAX_EACH = 10;
const ID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

/** What the browser kept can be old, damaged or changed by hand; only usable lines are read. */
export function parseLines(text: string): Line[] {
  try {
    const value: unknown = JSON.parse(text);
    if (!Array.isArray(value)) return [];
    return value
      .filter((l) => typeof l?.variantId === "string" && ID.test(l.variantId) && Number.isInteger(l?.quantity) && l.quantity >= 1)
      .map((l) => ({ variantId: l.variantId, quantity: Math.min(l.quantity, MAX_EACH) }))
      .slice(0, MAX_ITEMS);
  } catch {
    return [];
  }
}

export function withLine(lines: Line[], variantId: string, quantity: number): Line[] {
  return lines.some((l) => l.variantId === variantId)
    ? lines.map((l) => (l.variantId === variantId ? { variantId, quantity } : l))
    : [...lines, { variantId, quantity }];
}

export const withoutLine = (lines: Line[], variantId: string) => lines.filter((l) => l.variantId !== variantId);

export const count = (lines: { quantity: number }[]) => lines.reduce((t, l) => t + l.quantity, 0);

/**
 * The cart with other quantities, before the backend has answered: items without a line are left out. The same rules as
 * in the backend, whose answer replaces this a moment later.
 */
export function withQuantities(cart: Cart, lines: Line[]): Cart {
  const items = cart.items.flatMap((item): CartItem[] => {
    const line = lines.find((l) => l.variantId === item.variantId);
    if (!line) return [];
    const cannotBeBought = item.problem === "NOT_SOLD" || item.problem === "OUT_OF_STOCK";
    return [{
      ...item,
      quantity: line.quantity,
      problem: cannotBeBought ? item.problem : line.quantity > item.maxQuantity ? "NOT_ENOUGH" : null,
    }];
  });
  return {
    items,
    itemsTotalPaise: items
      .filter((i) => !i.problem || i.problem === "NOT_ENOUGH")
      .reduce((t, i) => t + i.pricePaise * i.quantity, 0),
    canCheckout: items.length > 0 && items.every((i) => !i.problem),
  };
}
