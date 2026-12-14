"use client";

import Link from "next/link";
import { CartIcon } from "@/features/ui/icons";
import { useCart } from "./CartContext";

/** Cart icon with the number of items; changes as soon as the cart changes. */
export function CartBadge() {
  const { count } = useCart();
  return (
    <Link
      href="/cart"
      aria-label={`Cart, ${count} ${count === 1 ? "item" : "items"}`}
      className="relative flex size-11 items-center justify-center rounded-[8px] hover:bg-grey"
    >
      <CartIcon />
      {count > 0 && (
        <span className="absolute top-1 right-0.5 min-w-5 rounded-full bg-brand px-1 text-center text-xs leading-5 font-semibold text-white">
          {count}
        </span>
      )}
    </Link>
  );
}
