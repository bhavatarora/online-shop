import { describe, expect, it } from "vitest";
import { missingText, moved, photoProblem } from "./photos";

describe("photos", () => {
  it("accepts JPEG and PNG up to 10 MB", () => {
    expect(photoProblem({ name: "a.jpg", type: "image/jpeg", size: 10 * 1024 * 1024 })).toBeNull();
    expect(photoProblem({ name: "a.png", type: "image/png", size: 1 })).toBeNull();
    expect(photoProblem({ name: "a.jpg", type: "image/jpeg", size: 10 * 1024 * 1024 + 1 })).toContain("larger than 10 MB");
    expect(photoProblem({ name: "a.heic", type: "image/heic", size: 1 })).toContain("a.heic");
  });

  it("moves a photo and leaves the others in order", () => {
    expect(moved(["a", "b", "c"], 2, 0)).toEqual(["c", "a", "b"]);
    expect(moved(["a", "b", "c"], 0, 1)).toEqual(["b", "a", "c"]);
    expect(moved(["a", "b"], 0, -1)).toEqual(["a", "b"]);
    expect(moved(["a", "b"], 1, 2)).toEqual(["a", "b"]);
  });

  it("says what is missing for publishing", () => {
    expect(missingText(["IMAGE"])).toBe("a photo");
    expect(missingText(["VARIANT", "IMAGE"])).toBe("a variant on sale and a photo");
  });
});
