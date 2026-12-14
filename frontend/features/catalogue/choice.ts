import type { Product } from "@/lib/types";

export type Choice = { sizeId?: string; colourId?: string };

/** A single choice is preselected. */
export function initialChoice(p: Product): Choice {
  return {
    sizeId: p.sizes.length === 1 ? p.sizes[0].id : undefined,
    colourId: p.colours.length === 1 ? p.colours[0].id : undefined,
  };
}

/** The variant for the choice, once every option the product has is chosen. */
export function chosenVariant(p: Product, c: Choice) {
  if (p.sizes.length > 0 && !c.sizeId) return undefined;
  if (p.colours.length > 0 && !c.colourId) return undefined;
  return p.variants.find((v) => v.sizeId === c.sizeId && v.colourId === c.colourId);
}

/**
 * Size buttons for the chosen colour: a size without a variant in that colour is
 * disabled (missing combination); a sold-out one can still be chosen.
 */
export function sizeStates(p: Product, c: Choice) {
  return p.sizes.map((s) => {
    const matching = p.variants.filter((v) => v.sizeId === s.id && (!c.colourId || v.colourId === c.colourId));
    return { ...s, exists: matching.length > 0, soldOut: matching.length > 0 && matching.every((v) => !v.inStock) };
  });
}

export function colourStates(p: Product) {
  return p.colours.map((col) => {
    const matching = p.variants.filter((v) => v.colourId === col.id);
    return { ...col, soldOut: matching.every((v) => !v.inStock) };
  });
}

/** Choosing a colour keeps the size only if that combination exists. */
export function chooseColour(p: Product, c: Choice, colourId: string): Choice {
  const keep = c.sizeId && p.variants.some((v) => v.sizeId === c.sizeId && v.colourId === colourId);
  return { colourId, sizeId: keep ? c.sizeId : p.sizes.length === 1 ? p.sizes[0].id : undefined };
}

/** Choosing a colour shows its photos first, then those for all colours. */
export function photosFor(p: Product, colourId?: string) {
  if (!colourId) return p.images;
  const own = p.images.filter((i) => i.colourId === colourId);
  const shared = p.images.filter((i) => !i.colourId);
  return own.length + shared.length > 0 ? [...own, ...shared] : p.images;
}
