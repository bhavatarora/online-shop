import { describe, expect, it } from "vitest";
import { LOGIN_ERRORS, safeReturnTo } from "./login-messages";

describe("login page", () => {
  it("has a message for each error the backend sends", () => {
    expect(Object.keys(LOGIN_ERRORS).sort()).toEqual(["blocked", "cancelled", "failed"]);
  });

  it("returns only to paths on this site", () => {
    expect(safeReturnTo("/orders?page=2")).toBe("/orders?page=2");
    expect(safeReturnTo(undefined)).toBe("/");
    expect(safeReturnTo("https://evil.example")).toBe("/");
    expect(safeReturnTo("//evil.example")).toBe("/");
    expect(safeReturnTo("/\\evil.example")).toBe("/");
    expect(safeReturnTo("/login?error=failed")).toBe("/");
  });
});
