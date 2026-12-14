import { describe, expect, it } from "vitest";
import { findSampleProduct } from "@/lib/sample-data";
import { chooseColour, chosenVariant, initialChoice, photosFor, sizeStates } from "./choice";

const shirt = findSampleProduct("classic-cotton-shirt-men")!;
const bottle = findSampleProduct("steel-water-bottle")!;
const giftBox = findSampleProduct("festive-gift-box")!;

describe("product choice", () => {
  it("preselects nothing when there are several choices", () => {
    expect(initialChoice(shirt)).toEqual({ sizeId: undefined, colourId: undefined });
  });

  it("uses the only variant of a product without options", () => {
    expect(chosenVariant(giftBox, initialChoice(giftBox))?.id).toBe("v-giftbox");
  });

  it("needs every option before a variant is chosen", () => {
    expect(chosenVariant(shirt, { sizeId: "s-m" })).toBeUndefined();
    expect(chosenVariant(shirt, { sizeId: "s-m", colourId: "c-white" })?.id).toBe("v-shirt-m-white");
  });

  it("disables a missing combination but keeps a sold-out one", () => {
    const states = sizeStates(shirt, { colourId: "c-white" });
    expect(states.find((s) => s.value === "XL")).toMatchObject({ exists: false });
    const sky = sizeStates(shirt, { colourId: "c-sky" });
    expect(sky.find((s) => s.value === "L")).toMatchObject({ exists: true, soldOut: true });
  });

  it("drops the size when the new colour does not have it", () => {
    expect(chooseColour(shirt, { sizeId: "s-xl", colourId: "c-sky" }, "c-white")).toEqual({ colourId: "c-white", sizeId: undefined });
    expect(chooseColour(shirt, { sizeId: "s-m" }, "c-sky")).toEqual({ colourId: "c-sky", sizeId: "s-m" });
  });

  it("shows the colour's photos, then those for all colours", () => {
    expect(photosFor(shirt, "c-sky").map((i) => i.alt)).toEqual([
      "Sky blue cotton shirt, front",
      "Close-up of the cotton fabric",
    ]);
  });

  it("works for a product with sizes only", () => {
    expect(sizeStates(bottle, {}).find((s) => s.value === "1 litre")).toMatchObject({ exists: true, soldOut: true });
  });
});
