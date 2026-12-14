import { describe, expect, it } from "vitest";
import { entryProblem, onHandAfter, shortfall, signed, variantText, withOnHand } from "./stock";

describe("stock entries", () => {
  it("shows the number on hand after saving", () => {
    expect(onHandAfter("RECEIVED", 20, 0)).toBe(20);
    expect(onHandAfter("DAMAGED", 2, 20)).toBe(18);
    expect(onHandAfter("COUNTED", 0, 18)).toBe(0);
    expect(onHandAfter("DAMAGED", 21, 20)).toBeNull();
    expect(onHandAfter("RECEIVED", 0, 20)).toBeNull();
    expect(onHandAfter("RECEIVED", 1.5, 20)).toBeNull();
    expect(onHandAfter("RECEIVED", null, 20)).toBeNull();
  });

  it("says what is wrong with an entry", () => {
    expect(entryProblem("RECEIVED", 20, "", 0)).toBeNull();
    expect(entryProblem("RECEIVED", null, "", 0)).toBe("Enter a number.");
    expect(entryProblem("RECEIVED", 100_001, "", 0)).toContain("1,00,000");
    expect(entryProblem("DAMAGED", 3, "Torn", 2)).toBe("Only 2 on hand.");
    expect(entryProblem("DAMAGED", 1, " ", 2)).toContain("note");
    expect(entryProblem("COUNTED", 0, "Nothing left", 2)).toBeNull();
  });

  it("knows a shortfall", () => {
    expect(shortfall({ onHand: 3, reserved: 4, available: 0 })).toBe(1);
    expect(shortfall({ onHand: 4, reserved: 4, available: 0 })).toBe(0);
    expect(withOnHand({ onHand: 9, reserved: 4, available: 5 }, 3)).toEqual({ onHand: 3, reserved: 4, available: 0 });
  });

  it("writes changes and variants", () => {
    expect([signed(20), signed(-2), signed(0)]).toEqual(["+20", "−2", "0"]);
    expect(variantText({ size: "M", colour: "Navy" })).toBe("M, Navy");
    expect(variantText({ size: null, colour: null })).toBe("");
  });
});
