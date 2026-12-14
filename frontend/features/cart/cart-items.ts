import type { CartItem, Product } from "@/lib/types";

export const MAX_ITEMS = 50;
export const MAX_EACH = 10;

export function cartImage(p: Product, colourId?: string | null) {
  return (
    (colourId && p.images.find((i) => i.colourId === colourId)) ||
    p.images.find((i) => !i.colourId) ||
    p.images[0] ||
    null
  );
}

export function addItem(items: CartItem[], p: Product, variantId: string, quantity = 1): CartItem[] {
  const v = p.variants.find((x) => x.id === variantId);
  if (!v || v.maxQuantity < 1) return items;
  const existing = items.find((i) => i.variantId === variantId);
  if (existing) {
    return items.map((i) =>
      i.variantId === variantId ? { ...i, quantity: Math.min(i.quantity + quantity, v.maxQuantity), maxQuantity: v.maxQuantity } : i,
    );
  }
  if (items.length >= MAX_ITEMS) return items;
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
      quantity: Math.min(quantity, v.maxQuantity),
      maxQuantity: v.maxQuantity,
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
