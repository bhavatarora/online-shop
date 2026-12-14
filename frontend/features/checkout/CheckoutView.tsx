"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useId, useState } from "react";
import { AddressForm, EMPTY_ADDRESS } from "@/features/account/AddressForm";
import { ApiFailure, fieldErrorsOf, useAddressChanges, useAddresses } from "@/features/account/useAccount";
import { usePlaceOrder, useQuote } from "@/features/orders/useOrders";
import { linkText, mainButton, outlineButton } from "@/features/ui/button";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { formatPhone, formatRupees } from "@/lib/format";
import { stateName } from "@/lib/indian-states";
import { keptCampaign } from "./campaign";

const METHODS = {
  ONLINE: { title: "Pay online", hint: "UPI, cards or net banking" },
  COD: { title: "Cash on delivery", hint: "Pay the courier when the parcel arrives" },
  DIRECT: { title: "Paid directly", hint: "" },
};
const MAX_ADDRESSES = 10;

function Notice({ title, href, link }: { title: string; href: string; link: string }) {
  return (
    <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
      <p className="text-lg font-medium">{title}</p>
      <Link href={href} className={`${mainButton} mt-4`}>{link}</Link>
    </div>
  );
}

export function CheckoutView() {
  const router = useRouter();
  const addressFormId = useId();
  const addresses = useAddresses();
  const { add } = useAddressChanges();
  const place = usePlaceOrder();
  const [chosenAddress, setChosenAddress] = useState<string>();
  const [adding, setAdding] = useState(false);
  const [chosenMethod, setChosenMethod] = useState<"ONLINE" | "COD" | "DIRECT">();
  // The same key is sent again after a failure, so an order that did arrive is not placed twice.
  const [key, setKey] = useState(() => crypto.randomUUID());
  const [leaving, setLeaving] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  const list = addresses.data ?? [];
  const address = list.find((a) => a.id === chosenAddress) ?? list.find((a) => a.isDefault) ?? list[0];
  const { data: quote, isError, isPlaceholderData } = useQuote(address?.id, addresses.isSuccess);

  // The browser's Back button, and Next.js for its own links, can bring this page back exactly as it was left.
  useEffect(() => {
    const back = () => setLeaving(false);
    window.addEventListener("pageshow", back);
    return () => {
      window.removeEventListener("pageshow", back);
      back();
    };
  }, []);

  if (addresses.isError || (isError && !quote)) {
    return <p role="alert" className="text-problem">Could not load the checkout. Please reload the page.</p>;
  }
  if (!quote || addresses.isPending) return <Loading>Loading the checkout…</Loading>;
  const { cart } = quote;
  if (!leaving && cart.items.length === 0) return <Notice title="Your cart is empty." href="/products" link="Browse products" />;
  if (!leaving && cart.items.some((i) => i.problem)) {
    return <Notice title="Some items in your cart need your attention." href="/cart" link="Back to cart" />;
  }

  const offers = quote.paymentMethods;
  const method = (offers.find((m) => m.method === chosenMethod && m.allowed) ?? offers.find((m) => m.allowed))?.method;
  const busy = place.isPending || leaving;
  const enteringAddress = adding || list.length === 0;
  const notServed = !!address && quote.areaServed === false && !isPlaceholderData;
  const canPlace = !!address && !enteringAddress && quote.areaServed === true && !!method && !isPlaceholderData && !busy;

  const submit = async () => {
    if (!address || !method) return;
    setMessage(null);
    try {
      const order = await place.mutateAsync({
        key,
        order: { addressId: address.id, paymentMethod: method, expectedTotalPaise: quote.totalPaise, campaignSource: keptCampaign() },
      });
      setLeaving(true);
      setKey(crypto.randomUUID());
      if (order.paymentUrl) window.location.assign(order.paymentUrl);
      else router.push(order.status === "AWAITING_PAYMENT" ? `/orders/${order.orderNumber}` : `/orders/${order.orderNumber}/result`);
    } catch (e) {
      const error = e instanceof ApiFailure ? e.error : undefined;
      switch (error?.code) {
        case "TOTAL_CHANGED": {
          const now = (error.details as { totalPaise: number }).totalPaise;
          setMessage(`The total has changed from ${formatRupees(quote.totalPaise)} to ${formatRupees(now)}. Please check the order and place it again if you agree.`);
          break;
        }
        case "AREA_NOT_SERVED":
          setMessage("We no longer deliver to this PIN code. Please choose another address.");
          break;
        case "PAYMENT_METHOD_NOT_ALLOWED":
          setMessage("This way to pay is not available for this order. Please choose another one.");
          break;
        case "INSUFFICIENT_STOCK":
        case "ITEM_NOT_SOLD":
        case "CART_EMPTY":
          setMessage("Something in your cart has changed.");
          break;
        case "KEY_REUSED":
          setKey(crypto.randomUUID());
          setMessage("An order was already placed from this page. Please look at My orders before placing another one.");
          break;
        case "NOT_FOUND":
          addresses.refetch();
          setMessage("This address no longer exists. Please choose another one.");
          break;
        default:
          setMessage("The order could not be placed. Please try again; it will not be placed twice.");
      }
    }
  };

  return (
    <div className="grid gap-8 pb-40 md:grid-cols-[1fr_340px] md:pb-0">
      <div className="flex min-w-0 flex-col gap-8">
        <section aria-labelledby="addr">
          <h2 id="addr" className="mb-3 text-xl font-semibold">Delivery address</h2>
          <fieldset className="flex flex-col gap-2" disabled={busy}>
            <legend className="sr-only">Choose an address</legend>
            {list.map((a) => (
              <label key={a.id} className={`flex cursor-pointer gap-3 rounded-[8px] border p-3 ${a.id === address?.id ? "border-brand bg-brand-light" : "border-line"}`}>
                <input type="radio" name="address" checked={a.id === address?.id} onChange={() => { setChosenAddress(a.id); setMessage(null); }} className="mt-1 size-5 shrink-0 accent-[var(--brand)]" />
                <span className="min-w-0 text-sm break-words">
                  <span className="block text-base font-medium">{a.recipientName}</span>
                  {[a.line1, a.line2, a.landmark, a.city].filter(Boolean).join(", ")}, {stateName(a.state)} {a.pinCode}
                  <span className="block text-muted">{formatPhone(a.phone)}</span>
                </span>
              </label>
            ))}
          </fieldset>
          {notServed && (
            <p role="alert" className="mt-2 text-sm font-medium text-problem">
              We do not deliver to PIN code {address.pinCode} yet. Please choose another address.
            </p>
          )}
          {enteringAddress ? (
            <div className="mt-3">
              <AddressForm
                title="New address"
                formId={addressFormId}
                submitLabel="Use this address"
                initial={EMPTY_ADDRESS}
                onCancel={list.length ? () => setAdding(false) : undefined}
                onSave={async (value) => {
                  try {
                    const added = await add.mutateAsync(value);
                    setChosenAddress(added.id);
                    setAdding(false);
                  } catch (e) {
                    return fieldErrorsOf(e);
                  }
                }}
              />
            </div>
          ) : (
            list.length < MAX_ADDRESSES && (
              <button type="button" className={`${outlineButton} mt-3`} disabled={busy} onClick={() => setAdding(true)}>Add an address</button>
            )
          )}
        </section>

        <section aria-labelledby="pay">
          <h2 id="pay" className="mb-3 text-xl font-semibold">Payment</h2>
          <fieldset className="flex flex-col gap-2" disabled={busy}>
            <legend className="sr-only">Choose how to pay</legend>
            {offers.filter((m) => m.allowed || m.reason !== "DISABLED").map((m) => (
              <label key={m.method} className={`flex gap-3 rounded-[8px] border p-3 ${m.allowed ? "cursor-pointer" : "cursor-not-allowed opacity-60"} ${method === m.method ? "border-brand bg-brand-light" : "border-line"}`}>
                <input type="radio" name="method" disabled={!m.allowed} checked={method === m.method} onChange={() => { setChosenMethod(m.method); setMessage(null); }} className="mt-1 size-5 shrink-0 accent-[var(--brand)]" />
                <span>
                  <span className="block font-medium">{METHODS[m.method].title}</span>
                  <span className="text-sm text-muted">{m.allowed ? METHODS[m.method].hint : "Not available for an order of this amount"}</span>
                </span>
              </label>
            ))}
          </fieldset>
          {!method && <p role="alert" className="mt-2 text-sm font-medium text-problem">There is no way to pay for this order right now. Please contact us.</p>}
        </section>

        <section aria-labelledby="ret">
          <h2 id="ret" className="mb-1 text-xl font-semibold">Returns</h2>
          <p className="text-sm whitespace-pre-line">{quote.returnPolicy.accepted ? quote.returnPolicy.text : "This shop does not accept returns."}</p>
        </section>
      </div>

      <aside className="h-fit rounded-[8px] bg-grey p-4">
        <h2 className="mb-3 text-lg font-semibold">Order summary</h2>
        <ul className="flex flex-col gap-2 text-sm">
          {cart.items.map((i) => (
            <li key={i.variantId} className="flex justify-between gap-4">
              <span className="min-w-0 break-words">
                {i.name}
                <span className="block text-muted">{[i.size && `Size ${i.size}`, i.colour, `Qty ${i.quantity}`].filter(Boolean).join(" · ")}</span>
              </span>
              <span>{formatRupees(i.pricePaise * i.quantity)}</span>
            </li>
          ))}
        </ul>
        <dl className="mt-4 flex flex-col gap-1 border-t border-line pt-3">
          <div className="flex justify-between"><dt>Items</dt><dd>{formatRupees(cart.itemsTotalPaise)}</dd></div>
          <div className="flex justify-between"><dt>Delivery</dt><dd>{quote.deliveryChargePaise === 0 ? "Free" : formatRupees(quote.deliveryChargePaise)}</dd></div>
          <div className="flex justify-between text-lg font-semibold"><dt>Total</dt><dd>{formatRupees(quote.totalPaise)}</dd></div>
        </dl>
        <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-page p-4 md:static md:mt-4 md:border-0 md:bg-transparent md:p-0">
          {message && <p role="alert" className="mb-2 text-sm font-medium text-problem">{message}</p>}
          {enteringAddress ? (
            <button key="address" type="submit" form={addressFormId} className={`${mainButton} w-full`} disabled={add.isPending}>
              {add.isPending && <Spinner />}
              {add.isPending ? "Saving…" : "Save address and continue"}
            </button>
          ) : (
            <>
              {notServed && <p className="mb-2 text-sm font-medium text-problem">We do not deliver to this address yet.</p>}
              <button key="place" type="button" className={`${mainButton} w-full`} disabled={!canPlace} onClick={submit}>
                {busy && <Spinner />}
                {busy ? (method === "ONLINE" ? "Opening the payment page…" : "Placing the order…") : `Place order · ${formatRupees(quote.totalPaise)}`}
              </button>
            </>
          )}
        </div>
        <p className="mt-3 text-sm text-muted"><Link href="/cart" className={linkText}>Back to cart</Link></p>
      </aside>
    </div>
  );
}
