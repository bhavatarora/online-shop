import { describe, expect, it } from "vitest";
import { shirt } from "@/lib/test-products";
import { addItem, itemCount, removeItem, setQuantity } from "./cart-items";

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

  it("adds several at once, up to 10", () => {
    const items = addItem([], shirt, "v-shirt-m-white", 3);
    expect(items[0].quantity).toBe(3);
    expect(addItem(items, shirt, "v-shirt-m-white", 9)[0].quantity).toBe(10);
    expect(addItem([], shirt, "v-shirt-m-white", 12)[0].quantity).toBe(10);
  });

  it("adds no more than there are in stock", () => {
    const items = addItem([], shirt, "v-shirt-xl-sky", 5);
    expect(items[0]).toMatchObject({ quantity: 2, maxQuantity: 2 });
    expect(setQuantity(items, "v-shirt-xl-sky", 3)[0].quantity).toBe(2);
    expect(addItem([], shirt, "v-shirt-l-sky", 1)).toEqual([]);
  });

  it("updates the count when an item is removed", () => {
    let items = addItem([], shirt, "v-shirt-m-white");
    items = setQuantity(addItem(items, shirt, "v-shirt-s-white"), "v-shirt-s-white", 3);
    expect(itemCount(items)).toBe(4);
    expect(itemCount(removeItem(items, "v-shirt-s-white"))).toBe(1);
  });
});
