import { describe, expect, it } from "vitest";
import schema from "@/lib/api/openapi.json";
import { changeLabel, changeValue, fromInput, GROUPS, limitText, parsePinCodes, toInput } from "./settings";

describe("settings", () => {
  it("shows money in rupees and sends paise", () => {
    expect(toInput("delivery.charge-paise", "2000")).toBe("20");
    expect(toInput("delivery.charge-paise", "2050")).toBe("20.50");
    expect(fromInput("delivery.charge-paise", "49")).toBe("4900");
    expect(fromInput("delivery.charge-paise", " 1,000.5 ")).toBe("100050");
    expect(fromInput("delivery.charge-paise", "19.99")).toBe("1999");
    expect(fromInput("delivery.charge-paise", "")).toBeNull();
    expect(fromInput("delivery.charge-paise", "-5")).toBeNull();
    expect(fromInput("delivery.charge-paise", "1.234")).toBeNull();
    expect(fromInput("orders.return-days", " 7 ")).toBe("7");
  });

  it("says the limits", () => {
    expect(limitText("delivery.charge-paise", 0, 100000)).toBe("₹0 to ₹1,000");
    expect(limitText("orders.return-days", 1, 60)).toBe("1 to 60");
    expect(limitText("orders.returns-accepted", null, null)).toBeNull();
  });

  it("reads pasted PIN codes", () => {
    expect(parsePinCodes("560001, 560038\n570001;560001  600001")).toEqual({ pinCodes: ["560001", "560038", "570001", "600001"], wrong: [] });
    expect(parsePinCodes("56000 012345 abc 560001")).toEqual({ pinCodes: ["560001"], wrong: ["56000", "012345", "abc"] });
    expect(parsePinCodes("  ")).toEqual({ pinCodes: [], wrong: [] });
  });

  it("writes the history in words", () => {
    expect(changeLabel("delivery.charge-paise")).toBe("Delivery charge");
    expect(changeLabel("delivery.pin.560038")).toBe("PIN code 560038");
    expect(changeValue("delivery.charge-paise", "4900")).toBe("₹49");
    expect(changeValue("payments.cod-enabled", "false")).toBe("Off");
    expect(changeValue("orders.return-reasons", "DEFECTIVE,WRONG_ITEM")).toBe("Defective, Wrong item");
    expect(changeValue("delivery.pin.560038", "inactive, Indiranagar")).toBe("Off, Indiranagar");
    expect(changeValue("delivery.pin.560038", null)).toBe("—");
  });

  it("names every setting once", () => {
    const keys = GROUPS.flatMap((g) => g.fields.map((f) => f.key));
    expect(new Set(keys).size).toBe(keys.length);
    expect(keys).toHaveLength(17);
    expect(schema.paths["/api/v1/admin/settings"]).toBeDefined();
  });
});
