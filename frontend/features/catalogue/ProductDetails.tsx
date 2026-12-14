"use client";

import Link from "next/link";
import { useState } from "react";
import type { Product, ReturnPolicy } from "@/lib/types";
import { mainButton, outlineButton } from "@/features/ui/button";
import { useCart } from "@/features/cart/CartContext";
import { Price } from "@/features/ui/Price";
import { ProductPhoto } from "./ProductPhoto";
import { chooseColour, chosenVariant, colourStates, initialChoice, photosFor, sizeStates, type Choice } from "./choice";

const optionButton =
  "relative min-h-11 min-w-11 rounded-[8px] border px-3 text-base transition-colors disabled:cursor-not-allowed disabled:border-dashed disabled:text-muted disabled:opacity-60";

/** Photos, price, size and colour buttons, description, packaging details and return policy. */
export function ProductDetails({ product, returnPolicy }: { product: Product; returnPolicy: ReturnPolicy }) {
  const [choice, setChoice] = useState<Choice>(() => initialChoice(product));
  const [photo, setPhoto] = useState(0);
  const [message, setMessage] = useState<string | null>(null);
  const [alert, setAlert] = useState(false);
  const cart = useCart();

  const photos = photosFor(product, choice.colourId);
  const shown = photos[Math.min(photo, photos.length - 1)] ?? null;
  const variant = chosenVariant(product, choice);
  const missing = [product.colours.length > 0 && !choice.colourId && "colour", product.sizes.length > 0 && !choice.sizeId && "size"].filter(Boolean);
  const colourName = product.colours.find((c) => c.id === choice.colourId)?.value;
  const sizeName = product.sizes.find((s) => s.id === choice.sizeId)?.value;

  let action: React.ReactNode;
  if (!variant) {
    action = (
      <button type="button" className={`${mainButton} w-full`} disabled>
        Choose a {missing.join(" and ") || "different option"}
      </button>
    );
  } else if (variant.inStock && cart.items.some((i) => i.variantId === variant.id)) {
    // The chosen size and colour are already in the cart: the main button takes the customer there.
    action = (
      <Link href="/cart" className={`${mainButton} w-full`}>
        Go to cart
      </Link>
    );
  } else if (variant.inStock) {
    action = (
      <button type="button" className={`${mainButton} w-full`} onClick={() => { cart.add(product, variant.id); setMessage(`Added to cart${sizeName || colourName ? `: ${[sizeName, colourName].filter(Boolean).join(", ")}` : ""}.`); }}>
        Add to cart
      </button>
    );
  } else {
    action = alert ? (
      <button type="button" className={`${outlineButton} w-full`} onClick={() => { setAlert(false); setMessage("Alert cancelled."); }}>
        Cancel alert
      </button>
    ) : (
      <button type="button" className={`${mainButton} w-full`} onClick={() => { setAlert(true); setMessage("We will email you when it is back in stock."); }}>
        Notify me
      </button>
    );
  }

  return (
    <div className="grid gap-8 pb-24 md:grid-cols-2 md:pb-0">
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
                  <button key={c.id} type="button" aria-pressed={selected} onClick={() => { setChoice(chooseColour(product, choice, c.id)); setPhoto(0); setMessage(null); }} className={`${optionButton} ${selected ? "border-brand bg-brand-light font-medium text-brand" : "border-line hover:border-brand"}`}>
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
                  <button key={s.id} type="button" disabled={!s.exists} aria-pressed={selected} onClick={() => { setChoice({ ...choice, sizeId: s.id }); setMessage(null); }} className={`${optionButton} ${selected ? "border-brand bg-brand-light font-medium text-brand" : "border-line hover:border-brand"}`}>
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

        {/* On a phone the main button stays at the bottom of the screen. */}
        <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-page p-4 md:static md:border-0 md:p-0">
          {action}
          <p role="status" className="mt-2 text-sm text-good empty:hidden">
            {message}
          </p>
        </div>

        <div>
          <h2 className="mb-1 font-semibold">Description</h2>
          <p className="text-ink">{product.description}</p>
        </div>

        <div>
          <h2 className="mb-1 font-semibold">Packaging details</h2>
          <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
            {product.netQuantity && (<><dt className="text-muted">Net quantity</dt><dd>{product.netQuantity}</dd></>)}
            {product.countryOfOrigin && (<><dt className="text-muted">Country of origin</dt><dd>{product.countryOfOrigin}</dd></>)}
            {product.manufacturerDetails && (<><dt className="text-muted">Manufacturer</dt><dd>{product.manufacturerDetails}</dd></>)}
          </dl>
        </div>

        <div>
          <h2 className="mb-1 font-semibold">Returns</h2>
          <p className="text-sm text-ink">{returnPolicy.accepted ? returnPolicy.text : "This shop does not accept returns."}</p>
        </div>
      </section>
    </div>
  );
}
