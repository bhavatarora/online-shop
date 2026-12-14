"use client";

import Link from "next/link";
import { useState } from "react";
import type { Address, PaymentMethod, ReturnPolicy } from "@/lib/types";
import { Loading } from "@/features/ui/Spinner";
import { useCart } from "@/features/cart/useCart";
import { deliveryChargeFor, sampleCodLimitPaise, sampleServedPins } from "@/lib/sample-data";
import { formatRupees } from "@/lib/format";
import { linkText, mainButton, outlineButton } from "@/features/ui/button";
import { AddressForm } from "@/features/account/AddressForm";
import { normalisePhone } from "@/lib/address-rules";
import { stateName } from "@/lib/indian-states";

const METHOD_TEXT: Record<"ONLINE" | "COD", { title: string; hint: string }> = {
  ONLINE: { title: "Pay online", hint: "UPI, cards or net banking" },
  COD: { title: "Cash on delivery", hint: "Pay the courier when the parcel arrives" },
};

export function CheckoutView({
  addresses: initialAddresses,
  returnPolicy,
}: {
  addresses: Address[];
  returnPolicy: ReturnPolicy;
}) {
  const [addresses, setAddresses] = useState(initialAddresses);
  const [addressId, setAddressId] = useState(initialAddresses.find((a) => a.isDefault)?.id ?? initialAddresses[0]?.id);
  const [adding, setAdding] = useState(initialAddresses.length === 0);
  const [method, setMethod] = useState<PaymentMethod>("ONLINE");
  const [placed, setPlaced] = useState(false);
  const cart = useCart();
  const items = cart.items.filter((i) => !i.problem);
  const blocked = cart.items.some((i) => i.problem);

  const address = addresses.find((a) => a.id === addressId);
  const areaServed = address ? sampleServedPins.includes(address.pinCode) : null;
  const itemsTotal = items.reduce((t, i) => t + i.pricePaise * i.quantity, 0);
  const delivery = deliveryChargeFor(itemsTotal);
  const total = itemsTotal + delivery;
  const codAllowed = total <= sampleCodLimitPaise;
  const canPlace = !!address && areaServed === true && (method === "ONLINE" || codAllowed);

  if (cart.isLoading) return <Loading>Loading your cart…</Loading>;
  if (!placed && (items.length === 0 || blocked)) {
    return (
      <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
        <p className="text-lg font-medium">{items.length === 0 ? "Your cart is empty." : "Some items in your cart need your attention."}</p>
        <Link href={items.length === 0 ? "/products" : "/cart"} className={`${mainButton} mt-4`}>
          {items.length === 0 ? "Browse products" : "Back to cart"}
        </Link>
      </div>
    );
  }

  if (placed) {
    return (
      <div className="rounded-[8px] bg-brand-light p-6">
        <p className="text-lg font-semibold">
          {method === "ONLINE" ? "Next, the payment page opens." : "Thank you, your order is received."}
        </p>
        <p className="mt-1">
          Prototype only: no order was placed. {method === "ONLINE" ? "Session 12 connects the payment page." : "We would contact you soon to confirm it."}
        </p>
        <Link href="/orders" className={`${outlineButton} mt-4`}>
          See my orders
        </Link>
      </div>
    );
  }

  return (
    <div className="grid gap-8 pb-28 md:grid-cols-[1fr_340px] md:pb-0">
      <div className="flex flex-col gap-8">
        <section aria-labelledby="addr">
          <h2 id="addr" className="mb-3 text-xl font-semibold">
            Delivery address
          </h2>
          <fieldset className="flex flex-col gap-2">
            <legend className="sr-only">Choose an address</legend>
            {addresses.map((a) => (
              <label key={a.id} className={`flex cursor-pointer gap-3 rounded-[8px] border p-3 ${a.id === addressId ? "border-brand bg-brand-light" : "border-line"}`}>
                <input type="radio" name="address" checked={a.id === addressId} onChange={() => setAddressId(a.id)} className="mt-1 size-5 accent-[var(--brand)]" />
                <span className="text-sm">
                  <span className="block font-medium text-base">{a.recipientName}</span>
                  {a.line1}
                  {a.line2 && `, ${a.line2}`}
                  {a.landmark && `, ${a.landmark}`}, {a.city}, {stateName(a.state)} {a.pinCode}
                  <span className="block text-muted">{a.phone}</span>
                </span>
              </label>
            ))}
          </fieldset>
          {areaServed === false && (
            <p className="mt-2 text-sm font-medium text-problem">We do not deliver to PIN code {address?.pinCode} yet. Please choose another address.</p>
          )}
          {adding ? (
            <div className="mt-3">
              <AddressForm
                title="New address"
                submitLabel="Use this address"
                onCancel={addresses.length ? () => setAdding(false) : undefined}
                onSave={async (v) => {
                  const a: Address = {
                    id: `new-${Date.now()}`,
                    recipientName: v.recipientName.trim(),
                    phone: normalisePhone(v.phone)!,
                    line1: v.line1.trim(),
                    line2: v.line2.trim() || undefined,
                    landmark: v.landmark.trim() || undefined,
                    city: v.city.trim(),
                    state: v.state,
                    pinCode: v.pinCode.trim(),
                    isDefault: false,
                  };
                  setAddresses([...addresses, a]);
                  setAddressId(a.id);
                  setAdding(false);
                }}
              />
            </div>
          ) : (
            <button type="button" className={`${outlineButton} mt-3`} onClick={() => setAdding(true)}>
              Add an address
            </button>
          )}
        </section>

        <section aria-labelledby="pay">
          <h2 id="pay" className="mb-3 text-xl font-semibold">
            Payment
          </h2>
          <fieldset className="flex flex-col gap-2">
            <legend className="sr-only">Choose how to pay</legend>
            {(["ONLINE", "COD"] as const).map((m) => {
              const allowed = m === "ONLINE" || codAllowed;
              return (
                <label key={m} className={`flex gap-3 rounded-[8px] border p-3 ${!allowed ? "cursor-not-allowed opacity-60" : "cursor-pointer"} ${method === m ? "border-brand bg-brand-light" : "border-line"}`}>
                  <input type="radio" name="method" disabled={!allowed} checked={method === m} onChange={() => setMethod(m)} className="mt-1 size-5 accent-[var(--brand)]" />
                  <span>
                    <span className="block font-medium">{METHOD_TEXT[m].title}</span>
                    <span className="text-sm text-muted">
                      {allowed ? METHOD_TEXT[m].hint : `Not available for orders above ${formatRupees(sampleCodLimitPaise)}`}
                    </span>
                  </span>
                </label>
              );
            })}
          </fieldset>
        </section>

        <section aria-labelledby="ret">
          <h2 id="ret" className="mb-1 text-xl font-semibold">
            Returns
          </h2>
          <p className="text-sm">{returnPolicy.text}</p>
        </section>
      </div>

      <aside className="h-fit rounded-[8px] bg-grey p-4">
        <h2 className="mb-3 text-lg font-semibold">Order summary</h2>
        <ul className="flex flex-col gap-2 text-sm">
          {items.map((i) => (
            <li key={i.variantId} className="flex justify-between gap-4">
              <span>
                {i.name}
                <span className="block text-muted">
                  {[i.size && `Size ${i.size}`, i.colour, `Qty ${i.quantity}`].filter(Boolean).join(" · ")}
                </span>
              </span>
              <span>{formatRupees(i.pricePaise * i.quantity)}</span>
            </li>
          ))}
        </ul>
        <dl className="mt-4 flex flex-col gap-1 border-t border-line pt-3">
          <div className="flex justify-between">
            <dt>Items</dt>
            <dd>{formatRupees(itemsTotal)}</dd>
          </div>
          <div className="flex justify-between">
            <dt>Delivery</dt>
            <dd>{delivery === 0 ? "Free" : formatRupees(delivery)}</dd>
          </div>
          <div className="flex justify-between text-lg font-semibold">
            <dt>Total</dt>
            <dd>{formatRupees(total)}</dd>
          </div>
        </dl>
        <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-page p-4 md:static md:mt-4 md:border-0 md:bg-transparent md:p-0">
          <button type="button" className={`${mainButton} w-full`} disabled={!canPlace} onClick={() => setPlaced(true)}>
            Place order · {formatRupees(total)}
          </button>
        </div>
        <p className="mt-3 text-sm text-muted">
          <Link href="/cart" className={linkText}>
            Back to cart
          </Link>
        </p>
      </aside>
    </div>
  );
}
