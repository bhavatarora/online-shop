import { describe, expect, it } from "vitest";
import { addressErrors, isPinCode, normalisePhone } from "./address-rules";

describe("phone", () => {
  it("stores Indian mobile numbers as +91 and 10 digits", () => {
    expect(normalisePhone("98765 43210")).toBe("+919876543210");
    expect(normalisePhone("+91 98765-43210")).toBe("+919876543210");
    expect(normalisePhone("09876543210")).toBe("+919876543210");
    expect(normalisePhone("919876543210")).toBe("+919876543210");
  });

  it("refuses numbers that are not Indian mobiles", () => {
    expect(normalisePhone("12345 67890")).toBeUndefined();
    expect(normalisePhone("98765")).toBeUndefined();
  });
});

describe("PIN code", () => {
  it("needs 6 digits not starting with 0", () => {
    expect(isPinCode("560038")).toBe(true);
    expect(isPinCode("060038")).toBe(false);
    expect(isPinCode("56003")).toBe(false);
    expect(isPinCode("56003a")).toBe(false);
  });
});

describe("address form", () => {
  it("lists every missing field", () => {
    const e = addressErrors({ recipientName: "", phone: "", line1: "", line2: "", landmark: "", city: "", state: "", pinCode: "" });
    expect(Object.keys(e).sort()).toEqual(["city", "line1", "phone", "pinCode", "recipientName", "state"]);
  });
});
