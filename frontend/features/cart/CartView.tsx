"use client";

import Link from "next/link";
import type { CartProblem } from "@/lib/types";
import { buildCart } from "@/lib/sample-data";
import { formatRupees } from "@/lib/format";
import { ProductPhoto } from "@/features/catalogue/ProductPhoto";
import { mainButton } from "@/features/ui/button";
import { QuantityStepper } from "@/features/ui/QuantityStepper";
import { useCart } from "./CartContext";

const PROBLEMS: Record<CartProblem, string> = {
  NOT_SOLD: "No longer sold. Please remove it.",
  OUT_OF_STOCK: "Sold out. Please remove it to continue.",
  NOT_ENOUGH: "Not enough in stock. Please lower the quantity.",
};

/** Items, quantity up to maxQuantity, remove, problems, items total. Checkout is disabled while there is a problem. */
export function CartView() {
  const { items, count, setQuantity, remove } = useCart();
  const cart = buildCart(items);

  if (items.length === 0) {
    return (
      <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
        <p className="text-lg font-medium">Your cart is empty.</p>
        <Link href="/products" className={`${mainButton} mt-4`}>
          Browse products
        </Link>
      </div>
    );
  }

  return (
    <div className="grid gap-8 pb-28 md:grid-cols-[1fr_320px] md:pb-0">
      <ul className="flex flex-col divide-y divide-line border-y border-line">
        {cart.items.map((item) => (
          <li key={item.variantId} className="flex gap-4 py-4">
            <Link href={`/products/${item.slug}`} className="w-20 shrink-0 sm:w-24">
              <ProductPhoto image={item.image} sizes="96px" small />
            </Link>
            <div className="flex flex-1 flex-col gap-2">
              <div className="flex flex-wrap justify-between gap-2">
                <div>
                  <Link href={`/products/${item.slug}`} className="font-medium hover:text-brand">
                    {item.name}
                  </Link>
                  <p className="text-sm text-muted">{[item.size && `Size ${item.size}`, item.colour].filter(Boolean).join(" · ")}</p>
                  <p className="text-sm text-muted">{formatRupees(item.pricePaise)} each</p>
                </div>
                <p className="font-semibold">{formatRupees(item.pricePaise * item.quantity)}</p>
              </div>
              {item.problem && <p className="text-sm font-medium text-problem">{PROBLEMS[item.problem]}</p>}
              <div className="flex flex-wrap items-center gap-4">
                {item.maxQuantity > 0 && (
                  <QuantityStepper
                    value={item.quantity}
                    max={item.maxQuantity}
                    onChange={(n) => setQuantity(item.variantId, n)}
                    label={`Quantity of ${item.name}`}
                  />
                )}
                <button type="button" className="min-h-11 text-problem hover:underline" onClick={() => remove(item.variantId)}>
                  Remove
                </button>
              </div>
            </div>
          </li>
        ))}
      </ul>

      <aside className="h-fit rounded-[8px] bg-grey p-4">
        <dl className="flex justify-between text-lg">
          <dt>Items total ({count})</dt>
          <dd className="font-semibold">{formatRupees(cart.itemsTotalPaise)}</dd>
        </dl>
        <p className="mt-1 text-sm text-muted">Delivery charge is added at checkout.</p>
        <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-page p-4 md:static md:mt-4 md:border-0 md:bg-transparent md:p-0">
          {!cart.canCheckout && <p className="mb-2 text-sm text-problem">Fix the items marked above to continue.</p>}
          {cart.canCheckout ? (
            <Link href="/checkout" className={`${mainButton} w-full`}>
              Checkout
            </Link>
          ) : (
            <button type="button" className={`${mainButton} w-full`} disabled>
              Checkout
            </button>
          )}
        </div>
      </aside>
    </div>
  );
}
