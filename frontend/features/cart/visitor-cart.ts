import type { Line } from "./cart-lines";

/* The cart of a visitor: only item and quantity, kept in this browser until they log in. */

const KEY = "happybag-cart";
const listeners = new Set<() => void>();
/** Used when the browser does not allow storage; the cart then lasts until the page is closed. */
let memory = "";

export function readVisitorCart(): string {
  try {
    return localStorage.getItem(KEY) ?? memory;
  } catch {
    return memory;
  }
}

export function writeVisitorCart(lines: Line[]) {
  memory = lines.length ? JSON.stringify(lines) : "";
  try {
    if (memory) localStorage.setItem(KEY, memory);
    else localStorage.removeItem(KEY);
  } catch {
    // See memory.
  }
  listeners.forEach((l) => l());
}

export function subscribeVisitorCart(listener: () => void) {
  const otherTab = (e: StorageEvent) => {
    if (e.key === KEY || e.key === null) {
      memory = "";
      listener();
    }
  };
  listeners.add(listener);
  window.addEventListener("storage", otherTab);
  return () => {
    listeners.delete(listener);
    window.removeEventListener("storage", otherTab);
  };
}
