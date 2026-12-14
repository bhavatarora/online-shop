import { describe, expect, it } from "vitest";
import { findSampleProduct } from "@/lib/sample-data";
import { addItem, itemCount, removeItem, setQuantity } from "./cart-items";

const shirt = findSampleProduct("classic-cotton-shirt-men")!;

describe("prototype cart", () => {
  it("adds a new item with the picture of its colour", () => {
    const items = addItem([], shirt, "v-shirt-s-sky");
    expect(items).toHaveLength(1);
    expect(items[0]).toMatchObject({ size: "S", colour: "Sky blue", quantity: 1, problem: null });
    expect(items[0].image?.alt).toBe("Sky blue cotton shirt, front");
  });

  it("adds one more of an item already in the cart, up to 10", () => {
    let items = addItem([], shirt, "v-shirt-m-white");
    items = addItem(items, shirt, "v-shirt-m-white");
    expect(items[0].quantity).toBe(2);
    expect(setQuantity(items, "v-shirt-m-white", 25)[0].quantity).toBe(10);
  });

  it("updates the count when an item is removed", () => {
    let items = addItem([], shirt, "v-shirt-m-white");
    items = setQuantity(addItem(items, shirt, "v-shirt-s-white"), "v-shirt-s-white", 3);
    expect(itemCount(items)).toBe(4);
    expect(itemCount(removeItem(items, "v-shirt-s-white"))).toBe(1);
  });
});
