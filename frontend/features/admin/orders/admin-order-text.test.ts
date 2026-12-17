import { describe, expect, it } from "vitest";
import {
  corrections, indiaDateTimeValue, indiaDay, instantFromIndia, leftToReturn, paiseFromRupees, reportedRange, rupeesValue,
} from "./admin-order-text";

describe("corrections", () => {
  it("offers only what the status allows", () => {
    expect(corrections("SHIPPED").map((c) => c.toStatus)).toEqual(["PACKED"]);
    expect(corrections("DELIVERED").map((c) => c.toStatus)).toEqual(["DELIVERED", "SHIPPED"]);
    expect(corrections("DELIVERED")[0].needsDate).toBe(true);
    expect(corrections("NOT_DELIVERED").map((c) => c.toStatus)).toEqual(["SHIPPED"]);
    expect(corrections("CONFIRMED")).toEqual([]);
  });
});

describe("India dates and times", () => {
  it("shows the calendar day in India, which starts 5½ hours before UTC", () => {
    expect(indiaDay(new Date("2026-12-16T19:00:00Z"))).toBe("2026-12-17");
    expect(indiaDay(new Date("2026-12-16T18:00:00Z"))).toBe("2026-12-16");
  });

  it("fills a date and time field in India time and reads it back as the same moment", () => {
    const at = new Date("2026-12-17T02:15:00Z");
    expect(indiaDateTimeValue(at)).toBe("2026-12-17T07:45");
    expect(instantFromIndia("2026-12-17T07:45")).toBe("2026-12-17T02:15:00.000Z");
  });
});

describe("amounts in rupees", () => {
  it("reads whole rupees and paise, and refuses the rest", () => {
    expect(paiseFromRupees("849")).toBe(84900);
    expect(paiseFromRupees(" 1,299.5 ")).toBe(129950);
    expect(paiseFromRupees("0.05")).toBe(5);
    expect(paiseFromRupees("0")).toBeNull();
    expect(paiseFromRupees("12.345")).toBeNull();
    expect(paiseFromRupees("-5")).toBeNull();
    expect(paiseFromRupees("abc")).toBeNull();
  });

  it("writes paise back for a form field", () => {
    expect(rupeesValue(84900)).toBe("849");
    expect(rupeesValue(84950)).toBe("849.50");
    expect(rupeesValue(5)).toBe("0.05");
  });
});

describe("returns", () => {
  it("counts what is left to return, leaving out rejected returns", () => {
    const order = {
      items: [{ id: "a", quantity: 3 }, { id: "b", quantity: 1 }],
      returns: [
        { status: "ACCEPTED", items: [{ orderItemId: "a", quantity: 2 }] },
        { status: "REJECTED", items: [{ orderItemId: "b", quantity: 1 }] },
      ],
    } as unknown as Parameters<typeof leftToReturn>[0];
    expect(leftToReturn(order)).toEqual({ a: 1, b: 1 });
  });

  it("allows reported days from delivery to the last day, but not after today", () => {
    expect(reportedRange("2026-12-10", 7, "2026-12-12")).toEqual({ min: "2026-12-10", max: "2026-12-12" });
    expect(reportedRange("2026-12-01", 7, "2026-12-20")).toEqual({ min: "2026-12-01", max: "2026-12-08" });
  });
});
