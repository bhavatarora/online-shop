import { describe, expect, it } from "vitest";
import { corrections, indiaDateTimeValue, indiaDay, instantFromIndia } from "./admin-order-text";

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
