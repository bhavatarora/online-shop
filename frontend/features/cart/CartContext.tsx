"use client";

import { useSyncExternalStore } from "react";
import type { CartItem, Product } from "@/lib/types";
import { sampleCartItems } from "@/lib/sample-data";
import { addItem, itemCount, removeItem, setQuantity } from "./cart-items";

/*
 * PROTOTYPE cart shared by the header, product page, cart and checkout. It is kept
 * in this browser tab (sessionStorage), so it survives a reload; nothing is sent to
 * a server. Session 10 replaces it with the real cart.
 */
const KEY = "happybag-prototype-cart";
const listeners = new Set<() => void>();
let items: CartItem[] | null = null;

function read(): CartItem[] {
  if (items === null) {
    try {
      const saved = sessionStorage.getItem(KEY);
      items = saved ? (JSON.parse(saved) as CartItem[]) : sampleCartItems;
    } catch {
      items = sampleCartItems;
    }
  }
  return items;
}

function update(change: (current: CartItem[]) => CartItem[]) {
  items = change(read());
  try {
    sessionStorage.setItem(KEY, JSON.stringify(items));
  } catch {
    // Storage may be blocked; the cart still works on this page.
  }
  listeners.forEach((l) => l());
}

const subscribe = (l: () => void) => {
  listeners.add(l);
  return () => listeners.delete(l);
};

export function useCart() {
  const current = useSyncExternalStore(subscribe, read, () => sampleCartItems);
  return {
    items: current,
    count: itemCount(current),
    add: (p: Product, variantId: string) => update((x) => addItem(x, p, variantId)),
    setQuantity: (variantId: string, quantity: number) => update((x) => setQuantity(x, variantId, quantity)),
    remove: (variantId: string) => update((x) => removeItem(x, variantId)),
  };
}
