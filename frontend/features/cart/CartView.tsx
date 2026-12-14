"use client";

import Link from "next/link";
import type { CartProblem } from "@/lib/types";
import { formatRupees } from "@/lib/format";
import { ProductPhoto } from "@/features/catalogue/ProductPhoto";
import { mainButton } from "@/features/ui/button";
import { QuantityStepper } from "@/features/ui/QuantityStepper";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { useCart } from "./useCart";

function problemText(problem: CartProblem, maxQuantity: number) {
  if (problem === "NOT_SOLD") return "No longer sold. Please remove it.";
  if (problem === "OUT_OF_STOCK") return "Sold out. Please remove it to continue.";
  return `Only ${maxQuantity} in stock. Please lower the quantity.`;
}

export function CartView() {
  const cart = useCart();

  if (cart.isLoading) return <Loading>Loading your cart…</Loading>;
  if (cart.isError) return <p role="alert" className="text-problem">Could not load your cart. Please reload the page.</p>;
  if (cart.items.length === 0) {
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
        {cart.items.map((item) => {
          const buyable = item.maxQuantity > 0;
          const details = [item.size && `Size ${item.size}`, item.colour].filter(Boolean).join(" · ");
          return (
            <li key={item.variantId} className="flex gap-4 py-4">
              <Link href={`/products/${item.slug}`} className="w-20 shrink-0 sm:w-24">
                <ProductPhoto image={item.image ?? null} sizes="96px" small />
              </Link>
              <div className="flex min-w-0 flex-1 flex-col gap-2">
                <div className="flex flex-wrap justify-between gap-2">
                  <div className="min-w-0">
                    <Link href={`/products/${item.slug}`} className="font-medium break-words hover:text-brand">
                      {item.name}
                    </Link>
                    {details && <p className="text-sm text-muted">{details}</p>}
                    <p className="text-sm text-muted">{formatRupees(item.pricePaise)} each</p>
                  </div>
                  {buyable && <p className="font-semibold">{formatRupees(item.pricePaise * item.quantity)}</p>}
                </div>
                {item.problem && <p className="text-sm font-medium text-problem">{problemText(item.problem, item.maxQuantity)}</p>}
                <div className="flex flex-wrap items-center gap-4">
                  {buyable && (
                    <QuantityStepper
                      value={item.quantity}
                      max={item.maxQuantity}
                      onChange={(n) => cart.setQuantity(item.variantId, Math.min(n, item.maxQuantity)).catch(() => undefined)}
                      label={`Quantity of ${item.name}`}
                    />
                  )}
                  <button type="button" className="min-h-11 text-problem hover:underline" aria-label={`Remove ${item.name}`} onClick={() => cart.remove(item.variantId)}>
                    Remove
                  </button>
                </div>
              </div>
            </li>
          );
        })}
      </ul>

      <aside className="h-fit rounded-[8px] bg-grey p-4">
        <dl className="flex justify-between text-lg">
          <dt>Items total ({cart.count})</dt>
          <dd className="flex items-center gap-2 font-semibold">
            {cart.saving && <Spinner className="size-4 text-brand" />}
            {formatRupees(cart.itemsTotalPaise)}
          </dd>
        </dl>
        <p className="mt-1 text-sm text-muted">Delivery charge is added at checkout.</p>
        {cart.failure && <p role="alert" className="mt-2 text-sm text-problem">{cart.failure}</p>}
        <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-page p-4 md:static md:mt-4 md:border-0 md:bg-transparent md:p-0">
          {!cart.canCheckout && <p className="mb-2 text-sm text-problem">Fix the items marked above to continue.</p>}
          {cart.canCheckout && !cart.saving ? (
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
