import { describe, expect, it } from "vitest";
import type { Cart, CartItem } from "@/lib/types";
import { count, parseLines, withLine, withoutLine, withQuantities } from "./cart-lines";

const item = (variantId: string, pricePaise: number, maxQuantity: number, problem: CartItem["problem"] = null): CartItem => ({
  variantId, slug: variantId, name: variantId, mrpPaise: pricePaise, pricePaise, quantity: 1, maxQuantity, problem,
});
const cart: Cart = { items: [item("shirt", 1000, 10), item("bottle", 500, 2), item("gone", 700, 0, "OUT_OF_STOCK")], itemsTotalPaise: 1500, canCheckout: false };

const id = (n: number) => `00000000-0000-0000-0000-${String(n).padStart(12, "0")}`;

describe("cart lines in the browser", () => {
  it("reads only what is usable", () => {
    expect(parseLines(JSON.stringify([{ variantId: id(1), quantity: 2 }]))).toEqual([{ variantId: id(1), quantity: 2 }]);
    expect(parseLines(JSON.stringify([{ variantId: id(1), quantity: 99 }, { variantId: id(2), quantity: 0 }, { quantity: 1 }, null, 7, { variantId: "x", quantity: 1 }])))
      .toEqual([{ variantId: id(1), quantity: 10 }]);
    expect(parseLines("")).toEqual([]);
    expect(parseLines("{}")).toEqual([]);
    expect(parseLines("not json")).toEqual([]);
    expect(parseLines(JSON.stringify(Array.from({ length: 60 }, (_, i) => ({ variantId: id(i), quantity: 1 }))))).toHaveLength(50);
  });

  it("adds, changes, removes and counts", () => {
    const lines = withLine(withLine([], "a", 2), "b", 1);
    expect(count(lines)).toBe(3);
    expect(withLine(lines, "a", 5)).toEqual([{ variantId: "a", quantity: 5 }, { variantId: "b", quantity: 1 }]);
    expect(withoutLine(lines, "a")).toEqual([{ variantId: "b", quantity: 1 }]);
  });
});

describe("cart shown before the backend answers", () => {
  it("has the new quantities and total", () => {
    const next = withQuantities(cart, [{ variantId: "shirt", quantity: 3 }, { variantId: "bottle", quantity: 2 }]);
    expect(next.items.map((i) => i.quantity)).toEqual([3, 2]);
    expect(next.itemsTotalPaise).toBe(4000);
    expect(next.canCheckout).toBe(true);
  });

  it("notices too many of an item and lets the problem go when there are fewer", () => {
    const tooMany = withQuantities(cart, [{ variantId: "bottle", quantity: 3 }]);
    expect(tooMany.items[0].problem).toBe("NOT_ENOUGH");
    expect(tooMany.canCheckout).toBe(false);
    expect(withQuantities(tooMany, [{ variantId: "bottle", quantity: 2 }]).canCheckout).toBe(true);
  });

  it("does not count what cannot be bought", () => {
    const next = withQuantities(cart, [{ variantId: "gone", quantity: 1 }, { variantId: "shirt", quantity: 1 }]);
    expect(next.itemsTotalPaise).toBe(1000);
    expect(next.canCheckout).toBe(false);
    expect(withQuantities(cart, []).canCheckout).toBe(false);
  });
});
