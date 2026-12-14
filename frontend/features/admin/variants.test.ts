import { describe, expect, it } from "vitest";
import { fillVariants, missingForPublish, optionInUse } from "./variants";

describe("variant table", () => {
  it("has one default variant without sizes or colours", () => {
    expect(fillVariants([], [], [])).toEqual([{ size: undefined, colour: undefined, active: true }]);
  });

  it("fills every combination of sizes and colours", () => {
    const rows = fillVariants(["S", "M"], ["Red", "Blue"], []);
    expect(rows.map((r) => `${r.size}/${r.colour}`)).toEqual(["S/Red", "S/Blue", "M/Red", "M/Blue"]);
  });

  it("works with sizes only", () => {
    expect(fillVariants(["500 ml", "1 litre"], [], []).map((r) => r.size)).toEqual(["500 ml", "1 litre"]);
  });

  it("keeps existing rows, ignoring upper and lower case", () => {
    const saved = { id: "v1", size: "m", colour: "red", sku: "X-1", active: false };
    const rows = fillVariants(["M"], ["Red", "Blue"], [saved]);
    expect(rows[0]).toBe(saved);
    expect(rows[1]).toEqual({ size: "M", colour: "Blue", active: true });
  });

  it("never drops a saved variant", () => {
    const saved = { id: "v1", size: "XL", active: true };
    const rows = fillVariants(["M"], [], [saved]);
    expect(rows).toContainEqual({ id: "v1", size: "XL", active: false });
  });
});

describe("options and publishing", () => {
  it("knows when a saved variant uses an option", () => {
    const variants = [{ id: "v1", size: "M", active: true }, { size: "L", active: true }];
    expect(optionInUse("size", "M", variants)).toBe(true);
    expect(optionInUse("size", "L", variants)).toBe(false);
  });

  it("needs an active variant and a photo", () => {
    expect(missingForPublish([{ active: false }], 0)).toEqual(["VARIANT", "IMAGE"]);
    expect(missingForPublish([{ active: true }], 1)).toEqual([]);
  });
});
