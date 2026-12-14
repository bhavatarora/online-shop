import { describe, expect, it } from "vitest";
import { campaignFrom } from "@/features/checkout/campaign";
import { cancelText, itemsText, minutesLeft, paymentText, resultOf } from "./order-text";

describe("orders in words", () => {
  it("says how and whether it was paid", () => {
    expect(paymentText({ paymentMethod: "ONLINE", paymentStatus: "PAID" })).toBe("Online: paid");
    expect(paymentText({ paymentMethod: "COD", paymentStatus: "PENDING" })).toBe("Cash on delivery: to be paid to the courier");
    expect(paymentText({ paymentMethod: "ONLINE", paymentStatus: "PENDING" })).toBe("Online: not paid yet");
  });

  it("says why it was cancelled", () => {
    expect(cancelText("EXPIRED")).toContain("time limit");
    expect(cancelText(null)).toBeNull();
  });

  it("counts pieces", () => {
    expect(itemsText({ firstItemName: "Shirt", itemCount: 1 })).toBe("Shirt");
    expect(itemsText({ firstItemName: "Shirt", itemCount: 3 })).toBe("Shirt · 3 items");
  });

  it("rounds the time left up", () => {
    const now = Date.parse("2026-12-14T10:00:00Z");
    expect(minutesLeft("2026-12-14T10:14:01Z", now)).toBe(15);
    expect(minutesLeft("2026-12-14T10:00:01Z", now)).toBe(1);
    expect(minutesLeft("2026-12-14T09:59:00Z", now)).toBe(0);
    expect(minutesLeft(null, now)).toBe(0);
  });

  it("knows the result of a payment", () => {
    expect(resultOf({ status: "AWAITING_PAYMENT", paymentStatus: "PENDING" })).toBe("checking");
    expect(resultOf({ status: "AWAITING_PAYMENT", paymentStatus: "PAID" })).toBe("checking"); // the order follows in a moment
    expect(resultOf({ status: "AWAITING_PAYMENT", paymentStatus: "NOT_COMPLETED" })).toBe("failed");
    expect(resultOf({ status: "CONFIRMED", paymentStatus: "PAID" })).toBe("confirmed");
    expect(resultOf({ status: "AWAITING_CONFIRMATION", paymentStatus: "PENDING" })).toBe("received");
    expect(resultOf({ status: "CANCELLED", paymentStatus: "PAID" })).toBe("cancelled");
  });

  it("reads the campaign of a visit", () => {
    expect(campaignFrom("?utm_source=instagram&utm_campaign=diwali")).toBe("instagram / diwali");
    expect(campaignFrom("?utm_source=instagram")).toBe("instagram");
    expect(campaignFrom("?q=shirt")).toBeNull();
    expect(campaignFrom(`?utm_source=${"x".repeat(200)}`)).toHaveLength(100);
  });
});
