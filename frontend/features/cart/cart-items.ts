import type { CartItem, Product } from "@/lib/types";

/** Cart limits from LLD section 5: at most 50 items and 10 of each. */
export const MAX_ITEMS = 50;
export const MAX_EACH = 10;

/** The cart picture: the first image of the colour, then the first for all colours, then the first image. */
export function cartImage(p: Product, colourId?: string) {
  return (
    (colourId && p.images.find((i) => i.colourId === colourId)) ||
    p.images.find((i) => !i.colourId) ||
    p.images[0] ||
    null
  );
}

/** Adds one of a variant, or one more of it, within the limits. */
export function addItem(items: CartItem[], p: Product, variantId: string): CartItem[] {
  const existing = items.find((i) => i.variantId === variantId);
  if (existing) {
    return items.map((i) => (i.variantId === variantId ? { ...i, quantity: Math.min(i.quantity + 1, i.maxQuantity, MAX_EACH) } : i));
  }
  if (items.length >= MAX_ITEMS) return items;
  const v = p.variants.find((x) => x.id === variantId);
  if (!v) return items;
  return [
    ...items,
    {
      variantId,
      slug: p.slug,
      name: p.name,
      size: p.sizes.find((s) => s.id === v.sizeId)?.value,
      colour: p.colours.find((c) => c.id === v.colourId)?.value,
      image: cartImage(p, v.colourId),
      mrpPaise: p.mrpPaise,
      pricePaise: p.pricePaise,
      quantity: 1,
      maxQuantity: MAX_EACH,
      problem: null,
    },
  ];
}

export function setQuantity(items: CartItem[], variantId: string, quantity: number): CartItem[] {
  return items.map((i) =>
    i.variantId === variantId ? { ...i, quantity: Math.max(1, Math.min(quantity, i.maxQuantity, MAX_EACH)) } : i,
  );
}

export const removeItem = (items: CartItem[], variantId: string) => items.filter((i) => i.variantId !== variantId);

export const itemCount = (items: CartItem[]) => items.reduce((t, i) => t + i.quantity, 0);
