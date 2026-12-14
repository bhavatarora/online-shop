import { describe, expect, it } from "vitest";
import { formatDate, formatDateTime, formatPhone, formatRupees } from "./format";

describe("formatRupees", () => {
  it("shows whole rupees without paise", () => {
    expect(formatRupees(129900)).toBe("₹1,299");
    expect(formatRupees(84900)).toBe("₹849");
    expect(formatRupees(0)).toBe("₹0");
  });

  it("shows paise only when they are not zero", () => {
    expect(formatRupees(129950)).toBe("₹1,299.50");
    expect(formatRupees(5)).toBe("₹0.05");
  });

  it("uses Indian grouping", () => {
    expect(formatRupees(10000000)).toBe("₹1,00,000");
  });
});

describe("dates", () => {
  it("shows times in India time", () => {
    expect(formatDateTime("2026-12-14T03:30:00Z")).toMatch(/14 Dec 2026.*9:00/);
  });

  it("shows a plain date on the same day everywhere", () => {
    expect(formatDate("2026-12-10")).toBe("10 Dec 2026");
  });
});

describe("formatPhone", () => {
  it("groups an Indian mobile number", () => {
    expect(formatPhone("+919876543210")).toBe("+91 98765 43210");
    expect(formatPhone("12345")).toBe("12345");
  });
});
