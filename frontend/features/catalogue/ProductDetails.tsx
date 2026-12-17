"use client";

import Link from "next/link";
import { useState } from "react";
import { formatRupees } from "@/lib/format";
import type { Product, ReturnPolicy } from "@/lib/types";
import { mainButton, outlineButton } from "@/features/ui/button";
import { ApiFailure } from "@/features/account/useAccount";
import { useMe } from "@/features/identity/useMe";
import { useStockAlert, useStockAlerts } from "@/features/notifications/useStockAlerts";
import { loginUrl } from "@/lib/api/client";
import { MAX_EACH } from "@/features/cart/cart-lines";
import { cartFailureText, useCart } from "@/features/cart/useCart";
import { Price } from "@/features/ui/Price";
import { QuantityStepper } from "@/features/ui/QuantityStepper";
import { Spinner } from "@/features/ui/Spinner";
import { ProductPhoto } from "./ProductPhoto";
import { chooseColour, chosenVariant, colourStates, initialChoice, photosFor, sizeStates, type Choice } from "./choice";

const optionButton =
  "relative min-h-11 min-w-11 rounded-[8px] border px-3 text-base transition-colors disabled:cursor-not-allowed disabled:border-dashed disabled:text-muted disabled:opacity-60";

export function ProductDetails({ product, returnPolicy }: { product: Product; returnPolicy: ReturnPolicy }) {
  const [choice, setChoice] = useState<Choice>(() => initialChoice(product));
  const [photo, setPhoto] = useState(0);
  const [quantity, setQuantity] = useState(1);
  const [message, setMessage] = useState<{ good: boolean; text: string } | null>(null);
  const [adding, setAdding] = useState(false);
  const cart = useCart();

  const photos = photosFor(product, choice.colourId);
  const shown = photos[Math.min(photo, photos.length - 1)] ?? null;
  const variant = chosenVariant(product, choice);
  const missing = [product.colours.length > 0 && !choice.colourId && "colour", product.sizes.length > 0 && !choice.sizeId && "size"].filter(Boolean);
  const colourName = product.colours.find((c) => c.id === choice.colourId)?.value;
  const sizeName = product.sizes.find((s) => s.id === choice.sizeId)?.value;

  const inCart = variant && cart.items.find((i) => i.variantId === variant.id);

  const choose = (next: Choice) => {
    setChoice(next);
    setQuantity(1);
    setMessage(null);
  };
  const add = async () => {
    if (!variant) return;
    setMessage(null);
    setAdding(true);
    const what = [sizeName, colourName].filter(Boolean).join(", ");
    try {
      await cart.setQuantity(variant.id, quantity);
      setMessage({ good: true, text: `Added to cart: ${quantity}${what ? ` × ${what}` : ""}.` });
    } catch (e) {
      setMessage({ good: false, text: cartFailureText(e) });
    } finally {
      setAdding(false);
    }
  };
  const changeInCart = async (n: number) => {
    if (!variant) return;
    setMessage(null);
    try {
      await cart.setQuantity(variant.id, n);
    } catch (e) {
      setMessage({ good: false, text: cartFailureText(e) });
    }
  };

  const max = variant?.maxQuantity ?? 0;
  const number = inCart ? inCart.quantity : quantity;

  let action: React.ReactNode;
  if (!variant) {
    action = (
      <button type="button" className={`${mainButton} w-full`} disabled>
        Choose a {missing.join(" and ") || "different option"}
      </button>
    );
  } else if (variant.inStock && inCart) {
    action = (
      <div className="flex items-center gap-3">
        <QuantityStepper value={number} max={max} label="Quantity in the cart"
          onChange={(n) => changeInCart(Math.min(n, max))} />
        <Link href="/cart" className={`${mainButton} flex-1`}>
          Go to cart
        </Link>
      </div>
    );
  } else if (variant.inStock) {
    action = (
      <div className="flex items-center gap-3">
        <QuantityStepper value={number} max={max} onChange={setQuantity} label="Quantity" />
        <button type="button" className={`${mainButton} flex-1`} disabled={adding || cart.isLoading} onClick={add}>
          {(adding || cart.isLoading) && <Spinner />}
          Add to cart
        </button>
      </div>
    );
  } else {
    action = <NotifyMe variantId={variant.id} onMessage={setMessage} />;
  }

  return (
    <div className="grid gap-8 pb-40 md:grid-cols-2 md:pb-0">
      <section aria-label="Photos" className="flex flex-col gap-3">
        <ProductPhoto image={shown} sizes="(min-width: 768px) 50vw, 100vw" />
        {photos.length > 1 && (
          <ul className="flex gap-2 overflow-x-auto">
            {photos.map((img, i) => (
              <li key={`${img.baseUrl}-${i}`} className="w-16 shrink-0">
                <button type="button" onClick={() => setPhoto(i)} aria-label={`Show photo ${i + 1}: ${img.alt}`} aria-pressed={i === photo} className={`block w-full rounded-[8px] border-2 ${i === photo ? "border-brand" : "border-transparent"}`}>
                  <ProductPhoto image={img} sizes="64px" small />
                </button>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="flex flex-col gap-6">
        <div>
          <h1 className="text-2xl font-semibold">{product.name}</h1>
          <div className="mt-2">
            <Price pricePaise={product.pricePaise} mrpPaise={product.mrpPaise} discountPercent={product.discountPercent} size="large" />
          </div>
        </div>

        {product.colours.length > 0 && (
          <fieldset>
            <legend className="mb-2 font-medium">
              Colour{colourName && <span className="font-normal text-muted">: {colourName}</span>}
            </legend>
            <div className="flex flex-wrap gap-2">
              {colourStates(product).map((c) => {
                const selected = c.id === choice.colourId;
                return (
                  <button key={c.id} type="button" aria-pressed={selected} onClick={() => { choose(chooseColour(product, choice, c.id)); setPhoto(0); }} className={`${optionButton} ${selected ? "border-brand bg-brand-light font-medium text-brand" : "border-line hover:border-brand"}`}>
                    {c.value}
                    {c.soldOut && <span className="ml-1 text-xs text-problem">(sold out)</span>}
                  </button>
                );
              })}
            </div>
          </fieldset>
        )}

        {product.sizes.length > 0 && (
          <fieldset>
            <legend className="mb-2 font-medium">
              Size{sizeName && <span className="font-normal text-muted">: {sizeName}</span>}
            </legend>
            <div className="flex flex-wrap gap-2">
              {sizeStates(product, choice).map((s) => {
                const selected = s.id === choice.sizeId;
                return (
                  <button key={s.id} type="button" disabled={!s.exists} aria-pressed={selected} onClick={() => choose({ ...choice, sizeId: s.id })} className={`${optionButton} ${selected ? "border-brand bg-brand-light font-medium text-brand" : "border-line hover:border-brand"}`}>
                    {s.value}
                    {s.exists && s.soldOut && <span className="ml-1 text-xs text-problem">(sold out)</span>}
                    {!s.exists && <span className="sr-only"> (not made in this colour)</span>}
                  </button>
                );
              })}
            </div>
          </fieldset>
        )}

        {variant && !variant.inStock && <p className="font-medium text-problem">This item is sold out.</p>}

        <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-page p-4 md:static md:border-0 md:p-0">
          {max > 0 && (
            <div className="mb-3 flex flex-wrap items-baseline justify-between gap-x-4">
              <p aria-live="polite">
                Total: <strong className="text-lg font-semibold">{formatRupees(product.pricePaise * number)}</strong>
                {number > 1 && <span className="text-sm text-muted"> ({number} × {formatRupees(product.pricePaise)})</span>}
              </p>
              {number >= max && (
                <p className={`text-sm ${number > max ? "text-problem" : "text-waiting"}`}>
                  {max < MAX_EACH ? `Only ${max} in stock` : `At most ${MAX_EACH} per customer`}
                </p>
              )}
            </div>
          )}
          {action}
          <p role="status" className={`mt-2 text-sm empty:hidden ${message?.good ? "text-good" : "text-problem"}`}>
            {message?.text}
          </p>
        </div>

        <div>
          <h2 className="mb-1 font-semibold">Description</h2>
          <p className="whitespace-pre-line break-words text-ink">{product.description}</p>
        </div>

        {(product.netQuantity || product.countryOfOrigin || product.manufacturerDetails) && (
          <div>
            <h2 className="mb-1 font-semibold">Packaging details</h2>
            <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
              {product.netQuantity && (<><dt className="text-muted">Net quantity</dt><dd>{product.netQuantity}</dd></>)}
              {product.countryOfOrigin && (<><dt className="text-muted">Country of origin</dt><dd>{product.countryOfOrigin}</dd></>)}
              {product.manufacturerDetails && (<><dt className="text-muted">Manufacturer</dt><dd>{product.manufacturerDetails}</dd></>)}
            </dl>
          </div>
        )}

        <div>
          <h2 className="mb-1 font-semibold">Returns</h2>
          <p className="text-sm text-ink">{returnPolicy.accepted ? returnPolicy.text : "This shop does not accept returns."}</p>
        </div>
      </section>
    </div>
  );
}

/**
 * For a sold-out item: Notify me, or Cancel alert when the customer waits for it already. A visitor goes to the login
 * first and comes back to this page.
 */
function NotifyMe({ variantId, onMessage }: {
  variantId: string;
  onMessage: (m: { good: boolean; text: string } | null) => void;
}) {
  const { data: me } = useMe();
  const loggedIn = me?.loggedIn === true;
  const alerts = useStockAlerts(loggedIn);
  const alert = useStockAlert();
  const waiting = alerts.data?.includes(variantId) ?? false;

  const toggle = async () => {
    if (!loggedIn) {
      window.location.assign(loginUrl(window.location.pathname + window.location.search));
      return;
    }
    onMessage(null);
    try {
      await alert.mutateAsync({ variantId, wait: !waiting });
      onMessage({ good: true, text: waiting ? "Alert cancelled." : "We will tell you when it is back, by notification and email." });
    } catch (e) {
      const code = e instanceof ApiFailure ? e.error?.code : undefined;
      onMessage({ good: false, text: code === "ITEM_AVAILABLE"
        ? "It is back in stock already. Please reload the page to buy it."
        : "Could not save the alert. Please try again." });
    }
  };

  return (
    <div className="flex flex-col gap-2">
      <p className="text-sm text-problem">Sold out</p>
      <button type="button" className={waiting ? `${outlineButton} w-full` : `${mainButton} w-full`}
        disabled={alert.isPending || (loggedIn && alerts.isPending)} onClick={toggle}>
        {alert.isPending && <Spinner />}
        {waiting ? "Cancel alert" : "Notify me"}
      </button>
    </div>
  );
}
