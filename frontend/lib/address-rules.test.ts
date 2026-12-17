import { describe, expect, it } from "vitest";
import { addressErrors, digitsOnly, isEmail, isPinCode, mobileDigits, mobileError, normalisePhone } from "./address-rules";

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

describe("number fields", () => {
  it("keep only digits, up to the length of the field", () => {
    expect(digitsOnly("98450 12345", 10)).toBe("9845012345");
    expect(digitsOnly("abc56003", 6)).toBe("56003");
    expect(digitsOnly("5600381", 6)).toBe("560038");
  });

  it("keep the 10 digits of a mobile number, also when it is pasted with +91", () => {
    expect(mobileDigits("98450 12345")).toBe("9845012345");
    expect(mobileDigits("+91 98450-12345")).toBe("9845012345");
    expect(mobileDigits("0091 9845012345")).toBe("9845012345");
    expect(mobileDigits("919845012345")).toBe("9845012345");
    expect(mobileDigits("9123456789" + "1")).toBe("9123456789");
    expect(mobileDigits("98a45")).toBe("9845");
  });

  it("say what is wrong with a 10-digit mobile number", () => {
    expect(mobileError("9845012345")).toBeUndefined();
    expect(mobileError("")).toBe("Enter the 10-digit mobile number.");
    expect(mobileError("98450")).toBe("The mobile number has 10 digits.");
    expect(mobileError("1845012345")).toBe("An Indian mobile number starts with 6, 7, 8 or 9.");
  });
});

describe("email", () => {
  it("catches typing mistakes", () => {
    expect(isEmail("meena@example.com")).toBe(true);
    expect(isEmail(" meena@example.com ")).toBe(true);
    expect(isEmail("meena@example")).toBe(false);
    expect(isEmail("meena example.com")).toBe(false);
  });
});
