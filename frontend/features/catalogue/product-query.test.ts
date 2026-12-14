import { describe, expect, it } from "vitest";
import { productsHref, readQuery } from "./product-query";

describe("product list address", () => {
  it("reads search, sorting, stock filter and page", () => {
    expect(readQuery({ q: " shirt ", sort: "price_asc", inStock: "true", page: "3" }))
      .toEqual({ q: "shirt", sort: "price_asc", inStock: true, page: 3 });
  });

  it("ignores what makes no sense", () => {
    const start = { q: "", sort: "newest", inStock: false, page: 1 };
    expect(readQuery({})).toEqual(start);
    expect(readQuery({ sort: "name", inStock: "yes", page: "-1" })).toEqual(start);
    expect(readQuery({ page: "1.5" })).toEqual(start);
    expect(readQuery({ page: "99999999999" })).toEqual(start);
    expect(readQuery({ q: ["shirt", "bottle"] }).q).toBe("shirt");
    expect(readQuery({ q: "x".repeat(500) }).q).toHaveLength(100);
  });

  it("writes the shortest address", () => {
    expect(productsHref(readQuery({}))).toBe("/products");
    expect(productsHref({ q: "shirt & tie", sort: "price_desc", inStock: true, page: 2 }))
      .toBe("/products?q=shirt+%26+tie&sort=price_desc&inStock=true&page=2");
  });
});
