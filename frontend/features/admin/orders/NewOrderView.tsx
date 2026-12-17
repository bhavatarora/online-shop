"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { addressErrors, digitsOnly, isEmail, mobileDigits, mobileError, type AddressInput } from "@/lib/address-rules";
import { INDIAN_STATES } from "@/lib/indian-states";
import { formatPhone, formatRupees } from "@/lib/format";
import { ApiFailure } from "@/features/account/useAccount";
import { useCustomers } from "@/features/admin/customers/useCustomers";
import { useStock } from "@/features/admin/stock/useStock";
import { mainButton, outlineButton } from "@/features/ui/button";
import { SearchIcon } from "@/features/ui/icons";
import { Spinner } from "@/features/ui/Spinner";
import { paiseFromRupees } from "./admin-order-text";

type Source = "WHATSAPP" | "PHONE" | "OTHER";
type Method = "COD" | "DIRECT";
type Line = { variantId: string; name: string; size?: string | null; colour?: string | null; quantity: number };
type Customer = { accountId: string; name: string; phone?: string | null };
type Quote = Schemas["OutsideOrderQuote"];

const input =
  "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none aria-[invalid=true]:border-problem";

/** The message under a field, once the admin has left it or pressed Place order. */
function FieldError({ id, message }: { id: string; message?: string }) {
  return message ? <span id={id} className="text-sm font-normal text-problem">{message}</span> : null;
}
const section = "flex flex-col gap-3 rounded-[8px] border border-line p-4";
const EMPTY: AddressInput = { recipientName: "", phone: "", line1: "", line2: "", landmark: "", city: "", state: "", pinCode: "" };

const WARNINGS: Record<Quote["warnings"][number], string> = {
  AREA_NOT_SERVED: "We do not deliver to this PIN code.",
  ABOVE_COD_LIMIT: "The total is above the limit for cash on delivery.",
  COD_DISABLED: "Cash on delivery is switched off in the settings, so this order must be paid directly.",
};

const variantText = (l: { size?: string | null; colour?: string | null }) => [l.size, l.colour].filter(Boolean).join(", ");

/** What went wrong when placing, in words for the admin. */
function placeProblem(error: unknown): string {
  const e = error instanceof ApiFailure ? error.error : undefined;
  switch (e?.code) {
    case "VALIDATION_FAILED":
      return e.fieldErrors?.map((f) => f.message).join(". ") || "Please check what you entered.";
    case "TOTAL_CHANGED":
      return "A price or the delivery charge changed. Check the new total below and place the order again.";
    case "AREA_NOT_SERVED":
      return "We do not deliver to this PIN code. Tick the box below to enter the order anyway.";
    case "PAYMENT_METHOD_NOT_ALLOWED":
      return "Cash on delivery is not possible for this order. Tick the box below if it is above the limit, or choose paid directly.";
    case "INSUFFICIENT_STOCK":
      return "There is not enough stock for some items. Lower the quantity or add stock first.";
    case "ITEM_NOT_SOLD":
      return "Some items are no longer sold. Remove them.";
    case "NOT_FOUND":
      return "This customer no longer exists. Choose another.";
    default:
      return "Could not place the order. Please try again.";
  }
}

export function NewOrderView() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [key] = useState(() => crypto.randomUUID());

  const [mode, setMode] = useState<"existing" | "new">("existing");
  const [customerTyped, setCustomerTyped] = useState("");
  const [customerQ, setCustomerQ] = useState("");
  const [customer, setCustomer] = useState<Customer | null>(null);
  const [newCustomer, setNewCustomer] = useState({ name: "", phone: "", email: "" });
  const [source, setSource] = useState<Source>("WHATSAPP");

  const [itemTyped, setItemTyped] = useState("");
  const [itemQ, setItemQ] = useState("");
  const [lines, setLines] = useState<Line[]>([]);

  const [address, setAddress] = useState<AddressInput>(EMPTY);
  const [method, setMethod] = useState<Method>("COD");
  const [reference, setReference] = useState("");
  const [discountText, setDiscountText] = useState("");
  const [discountReason, setDiscountReason] = useState("");
  const [override, setOverride] = useState(false);

  /** What the server refused, with the form as it was then; it disappears once anything in the form changes. */
  const [refused, setRefused] = useState<{ message: string; form: string } | null>(null);
  const [placing, setPlacing] = useState(false);
  const [touched, setTouched] = useState<Record<string, boolean>>({});
  const [submitted, setSubmitted] = useState(false);

  const customers = useCustomers(customerQ, 1);
  const stock = useStock(itemQ, "ALL", 1);
  const discountPaise = discountText.trim() === "" ? 0 : paiseFromRupees(discountText);
  const pin = /^[1-9]\d{5}$/.test(address.pinCode.trim()) ? address.pinCode.trim() : null;

  const quote = useQuery({
    queryKey: ["admin", "orders", "quote", lines.map((l) => [l.variantId, l.quantity]), pin, method, discountPaise],
    enabled: lines.length > 0 && discountPaise !== null && lines.every((l) => l.quantity >= 1 && l.quantity <= 1000),
    queryFn: async () => {
      const { data, error } = await browserApi().POST("/api/v1/admin/orders/quote", {
        body: { items: lines.map((l) => ({ variantId: l.variantId, quantity: l.quantity })), pinCode: pin, paymentMethod: method,
          discountPaise: discountPaise ?? 0 },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });

  // Name and phone of the person receiving the parcel start as the customer's.
  const fillAddress = (name: string, phone?: string | null) =>
    setAddress((a) => ({
      ...a,
      recipientName: a.recipientName || name,
      phone: a.phone || (phone ? phone.replace(/^\+91/, "") : ""),
    }));

  // After a pick the search starts empty again, ready for the next item.
  const addLine = (row: Schemas["StockRow"]) => {
    setItemTyped("");
    setItemQ("");
    setLines((before) => before.some((l) => l.variantId === row.variantId)
      ? before.map((l) => (l.variantId === row.variantId ? { ...l, quantity: l.quantity + 1 } : l))
      : [...before, { variantId: row.variantId, name: row.productName, size: row.size, colour: row.colour, quantity: 1 }]);
  };

  const warnings = quote.data?.warnings ?? [];
  const overridable = warnings.some((w) => w === "AREA_NOT_SERVED" || w === "ABOVE_COD_LIMIT");
  const lineProblem = (variantId: string) => quote.data?.items.find((i) => i.variantId === variantId);

  /** Mistakes of each field, checked as the admin types; shown once the field is left or the order is placed. */
  const fieldErrors: Record<string, string | undefined> = {
    ...(mode === "new" ? {
      "newCustomer.name": newCustomer.name.trim() ? undefined : "Enter the customer's name.",
      "newCustomer.phone": mobileError(newCustomer.phone),
      "newCustomer.email": newCustomer.email.trim() && !isEmail(newCustomer.email)
        ? "Enter an email address such as name@example.com." : undefined,
    } : {}),
    ...Object.fromEntries(Object.entries(addressErrors(address)).map(([k, v]) => [`address.${k}`, v])),
    "address.phone": mobileError(address.phone),
    reference: method === "DIRECT" && !reference.trim() ? "Enter the reference of the payment." : undefined,
    discount: discountPaise === null ? "Enter the discount in rupees, such as 100 or 99.50." : undefined,
    discountReason: (discountPaise ?? 0) > 0 && !discountReason.trim() ? "Enter why there is a discount." : undefined,
  };
  const shown = (field: string) => (touched[field] || submitted ? fieldErrors[field] : undefined);
  const touch = (field: string) => setTouched((t) => ({ ...t, [field]: true }));
  /** The attributes that mark a field and link it to its message. */
  const marks = (field: string) => ({
    onBlur: () => touch(field),
    "aria-invalid": Boolean(shown(field)),
    "aria-describedby": shown(field) ? `${field}-error` : undefined,
  });

  /** The browser's own checks, so most mistakes show before anything is sent. */
  function mistakes(): string[] {
    const list: string[] = [];
    if (mode === "existing" && !customer) list.push("Choose the customer.");
    if (lines.length === 0) list.push("Add at least one item.");
    if (lines.some((l) => l.quantity < 1 || l.quantity > 1000)) list.push("Each quantity must be from 1 to 1,000.");
    if (Object.values(fieldErrors).some(Boolean)) list.push("Please correct the fields marked in red.");
    if (quote.data?.items.some((i) => i.problem)) list.push("Some items are not sold or not in stock; change them first.");
    if (warnings.includes("COD_DISABLED") && method === "COD") list.push(WARNINGS.COD_DISABLED);
    if (overridable && !override) list.push("Tick the box to enter the order beyond the limits, or change it.");
    return list;
  }

  // After the first Place order, the list of what is missing follows every change at once.
  const formNow = JSON.stringify([mode, customer, newCustomer, source, lines, address, method, reference, discountText,
    discountReason, override]);
  const problems = [
    ...(submitted ? mistakes() : []),
    ...(refused && refused.form === formNow ? [refused.message] : []),
  ];

  async function place() {
    setSubmitted(true);
    setRefused(null);
    if (mistakes().length > 0 || !quote.data) return;
    setPlacing(true);
    try {
      const { data, error } = await browserApi().POST("/api/v1/admin/orders", {
        params: { header: { "Idempotency-Key": key } },
        body: {
          accountId: mode === "existing" ? customer!.accountId : null,
          newCustomer: mode === "new" ? { name: newCustomer.name, phone: newCustomer.phone, email: newCustomer.email || null } : undefined,
          source,
          items: lines.map((l) => ({ variantId: l.variantId, quantity: l.quantity })),
          address: { ...address, state: address.state as Schemas["TypedAddress"]["state"], line2: address.line2 || null,
            landmark: address.landmark || null },
          paymentMethod: method,
          paymentReference: method === "DIRECT" ? reference : null,
          discountPaise: discountPaise ?? 0,
          discountReason: (discountPaise ?? 0) > 0 ? discountReason : null,
          expectedTotalPaise: quote.data.totalPaise,
          overrideLimits: override,
        },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      queryClient.invalidateQueries({ queryKey: ["admin", "orders"] });
      queryClient.invalidateQueries({ queryKey: ["admin", "stock"] });
      router.push(`/admin/orders/${data.orderNumber}`);
    } catch (e) {
      setRefused({ message: placeProblem(e), form: formNow });
      if (e instanceof ApiFailure && e.error?.code === "TOTAL_CHANGED") void quote.refetch();
      setPlacing(false);
    }
  }

  return (
    <div className="flex max-w-3xl flex-col gap-6">
      <p className="text-sm">
        <Link href="/admin/orders" className="text-brand hover:underline">Orders</Link>
      </p>
      <h1 className="text-[28px] font-semibold">New WhatsApp or phone order</h1>

      <section aria-labelledby="who" className={section}>
        <h2 id="who" className="text-xl font-semibold">1. Customer</h2>
        <div className="flex flex-wrap gap-4 text-sm">
          <label className="flex min-h-11 items-center gap-2">
            <input type="radio" name="mode" checked={mode === "existing"} onChange={() => setMode("existing")} />
            Existing customer
          </label>
          <label className="flex min-h-11 items-center gap-2">
            <input type="radio" name="mode" checked={mode === "new"} onChange={() => setMode("new")} />
            New customer
          </label>
        </div>
        {mode === "existing" ? (
          customer ? (
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-[8px] bg-grey p-3 text-sm">
              <span>
                <span className="font-medium">{customer.name}</span>
                {customer.phone && <span className="text-muted"> · {formatPhone(customer.phone)}</span>}
              </span>
              <button type="button" className={outlineButton} onClick={() => setCustomer(null)}>Change</button>
            </div>
          ) : (
            <>
              {submitted && <p className="text-sm text-problem">Choose the customer, or add a new one.</p>}
              <form role="search" className="flex w-full sm:w-96"
                onSubmit={(e) => { e.preventDefault(); setCustomerQ(customerTyped.trim()); }}>
                <label htmlFor="customer-search" className="sr-only">Search customers by name, phone or email</label>
                <input id="customer-search" type="search" value={customerTyped} onChange={(e) => setCustomerTyped(e.target.value)}
                  placeholder="Name, phone or email" className={`${input} rounded-r-none border-r-0`} />
                <button type="submit" aria-label="Search"
                  className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
                  {customers.isFetching ? <Spinner /> : <SearchIcon className="size-5" />}
                </button>
              </form>
              {customerQ && customers.data && (
                customers.data.items.length === 0 ? (
                  <p className="text-sm text-muted">No customer matches “{customerQ}”. Add a new customer instead.</p>
                ) : (
                  <ul className="flex flex-col gap-1">
                    {customers.data.items.slice(0, 8).map((c) => (
                      <li key={c.accountId}>
                        <button type="button" className="flex min-h-11 w-full items-center justify-between gap-2 rounded-[8px] border border-line px-3 text-left text-sm hover:border-brand"
                          onClick={() => {
                            setCustomer({ accountId: c.accountId, name: c.name || "(no name)", phone: c.phone });
                            fillAddress(c.name ?? "", c.phone);
                            setCustomerTyped("");
                            setCustomerQ("");
                          }}>
                          <span className="font-medium">{c.name || "(no name)"}</span>
                          <span className="text-muted">{c.phone ? formatPhone(c.phone) : c.email ?? ""}</span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )
              )}
            </>
          )
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="flex flex-col gap-1 text-sm font-medium">
              Name
              <input maxLength={100} value={newCustomer.name} className={input} {...marks("newCustomer.name")}
                onChange={(e) => setNewCustomer({ ...newCustomer, name: e.target.value })}
                onBlur={() => { touch("newCustomer.name"); fillAddress(newCustomer.name, newCustomer.phone); }} />
              <FieldError id="newCustomer.name-error" message={shown("newCustomer.name")} />
            </label>
            <label className="flex flex-col gap-1 text-sm font-medium">
              Mobile number <span className="font-normal text-muted">(10 digits)</span>
              <input inputMode="numeric" autoComplete="tel-national" maxLength={16} placeholder="9876543210"
                value={newCustomer.phone} className={input} {...marks("newCustomer.phone")}
                onChange={(e) => setNewCustomer({ ...newCustomer, phone: mobileDigits(e.target.value) })}
                onBlur={() => {
                  touch("newCustomer.phone");
                  if (!mobileError(newCustomer.phone)) fillAddress(newCustomer.name, newCustomer.phone);
                }} />
              <FieldError id="newCustomer.phone-error" message={shown("newCustomer.phone")} />
            </label>
            <label className="flex flex-col gap-1 text-sm font-medium sm:col-span-2">
              Email <span className="font-normal text-muted">(optional)</span>
              <input type="email" maxLength={254} value={newCustomer.email} className={input} {...marks("newCustomer.email")}
                onChange={(e) => setNewCustomer({ ...newCustomer, email: e.target.value })} />
              <FieldError id="newCustomer.email-error" message={shown("newCustomer.email")} />
            </label>
          </div>
        )}
        <label className="flex flex-col gap-1 text-sm font-medium sm:w-60">
          Ordered by
          <select value={source} onChange={(e) => setSource(e.target.value as Source)} className={input}>
            <option value="WHATSAPP">WhatsApp</option>
            <option value="PHONE">Phone</option>
            <option value="OTHER">Other</option>
          </select>
        </label>
      </section>

      <section aria-labelledby="items" className={section}>
        <h2 id="items" className="text-xl font-semibold">2. Items</h2>
        <form role="search" className="flex w-full sm:w-96" onSubmit={(e) => { e.preventDefault(); setItemQ(itemTyped.trim()); }}>
          <label htmlFor="item-search" className="sr-only">Search products by name or SKU</label>
          <input id="item-search" type="search" value={itemTyped} onChange={(e) => setItemTyped(e.target.value)}
            placeholder="Product name or SKU" className={`${input} rounded-r-none border-r-0`} />
          <button type="submit" aria-label="Search"
            className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
            {stock.isFetching ? <Spinner /> : <SearchIcon className="size-5" />}
          </button>
        </form>
        {itemQ && stock.data && (
          stock.data.items.length === 0 ? (
            <p className="text-sm text-muted">No product matches “{itemQ}”.</p>
          ) : (
            <ul className="flex flex-col gap-1">
              {stock.data.items.slice(0, 10).map((r) => (
                <li key={r.variantId}>
                  <button type="button" disabled={r.available === 0} onClick={() => addLine(r)}
                    className="flex min-h-11 w-full items-center justify-between gap-2 rounded-[8px] border border-line px-3 text-left text-sm hover:border-brand disabled:cursor-not-allowed disabled:opacity-50">
                    <span>
                      <span className="font-medium">{r.productName}</span>
                      {variantText(r) && <span className="text-muted"> · {variantText(r)}</span>}
                    </span>
                    <span className={r.available === 0 ? "text-problem" : "text-muted"}>
                      {r.available === 0 ? "Sold out" : `${r.available} available · Add`}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )
        )}
        {lines.length === 0 ? (
          <p className={`text-sm ${submitted ? "text-problem" : "text-muted"}`}>
            {submitted ? "Add at least one item: search above and click it." : "No items yet. Search above and add them."}
          </p>
        ) : (
          <ul className="flex flex-col divide-y divide-line rounded-[8px] border border-line">
            {lines.map((l) => {
              const q = lineProblem(l.variantId);
              return (
                <li key={l.variantId} className="flex flex-wrap items-center justify-between gap-2 p-3 text-sm">
                  <span>
                    <span className="font-medium">{l.name}</span>
                    {variantText(l) && <span className="text-muted"> · {variantText(l)}</span>}
                    {q && <span className="block text-muted">{formatRupees(q.pricePaise)} each · {q.available} available</span>}
                    {q?.problem === "NOT_ENOUGH" && <span className="block text-problem">Only {q.available} in stock</span>}
                    {q?.problem === "NOT_SOLD" && <span className="block text-problem">No longer sold</span>}
                  </span>
                  <span className="flex items-center gap-2">
                    <label className="sr-only" htmlFor={`qty-${l.variantId}`}>Quantity of {l.name}</label>
                    <input id={`qty-${l.variantId}`} type="number" min={1} max={1000} value={l.quantity}
                      onChange={(e) => setLines(lines.map((x) => (x.variantId === l.variantId ? { ...x, quantity: Number(e.target.value) } : x)))}
                      className="min-h-11 w-24 rounded-[8px] border border-line px-2 text-right focus:border-brand focus:outline-none" />
                    <button type="button" className="min-h-11 px-2 text-problem hover:underline"
                      onClick={() => setLines(lines.filter((x) => x.variantId !== l.variantId))}>Remove</button>
                  </span>
                </li>
              );
            })}
          </ul>
        )}
      </section>

      <section aria-labelledby="where" className={section}>
        <h2 id="where" className="text-xl font-semibold">3. Delivery address</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          {([
            ["recipientName", "Full name", 100, ""],
            ["phone", "Mobile number (10 digits)", 16, "numeric"],
            ["line1", "House number and street", 150, ""],
            ["line2", "Area (optional)", 150, ""],
            ["landmark", "Landmark (optional)", 100, ""],
            ["city", "City or town", 80, ""],
            ["pinCode", "PIN code", 6, "numeric"],
          ] as const).map(([field, label, max, mode]) => (
            <label key={field} className={`flex flex-col gap-1 text-sm font-medium ${field.startsWith("line") ? "sm:col-span-2" : ""}`}>
              {label}
              <input maxLength={max} inputMode={mode || undefined} value={address[field] ?? ""} className={input}
                {...marks(`address.${field}`)}
                onChange={(e) => {
                  // Number fields keep only digits: 10 for the mobile number, 6 for the PIN code.
                  const v = field === "phone" ? mobileDigits(e.target.value)
                    : field === "pinCode" ? digitsOnly(e.target.value, 6) : e.target.value;
                  setAddress({ ...address, [field]: v });
                }} />
              <FieldError id={`address.${field}-error`} message={shown(`address.${field}`)} />
            </label>
          ))}
          <label className="flex flex-col gap-1 text-sm font-medium">
            State
            <select value={address.state} className={input} {...marks("address.state")}
              onChange={(e) => { setAddress({ ...address, state: e.target.value as AddressInput["state"] }); touch("address.state"); }}>
              <option value="">Choose…</option>
              {INDIAN_STATES.map((s) => <option key={s.code} value={s.code}>{s.name}</option>)}
            </select>
            <FieldError id="address.state-error" message={shown("address.state")} />
          </label>
        </div>
      </section>

      <section aria-labelledby="pay" className={section}>
        <h2 id="pay" className="text-xl font-semibold">4. Payment and discount</h2>
        <div className="flex flex-wrap gap-4 text-sm">
          <label className="flex min-h-11 items-center gap-2">
            <input type="radio" name="method" checked={method === "COD"} onChange={() => setMethod("COD")} />
            Cash on delivery
          </label>
          <label className="flex min-h-11 items-center gap-2">
            <input type="radio" name="method" checked={method === "DIRECT"} onChange={() => setMethod("DIRECT")} />
            Already paid to the shop (UPI, bank transfer)
          </label>
        </div>
        {method === "DIRECT" && (
          <label className="flex flex-col gap-1 text-sm font-medium">
            Payment reference
            <input maxLength={100} value={reference} onChange={(e) => setReference(e.target.value)} className={input}
              {...marks("reference")} />
            <FieldError id="reference-error" message={shown("reference")} />
          </label>
        )}
        <div className="grid gap-3 sm:grid-cols-2">
          <label className="flex flex-col gap-1 text-sm font-medium">
            Discount in rupees <span className="font-normal text-muted">(optional)</span>
            <input inputMode="decimal" maxLength={12} value={discountText} className={input} {...marks("discount")}
              onChange={(e) => setDiscountText(e.target.value.replace(/[^\d.,]/g, ""))} />
            <FieldError id="discount-error" message={shown("discount")} />
          </label>
          {(discountPaise ?? 0) > 0 && (
            <label className="flex flex-col gap-1 text-sm font-medium">
              Reason for the discount
              <input maxLength={200} value={discountReason} onChange={(e) => setDiscountReason(e.target.value)} className={input}
                {...marks("discountReason")} />
              <FieldError id="discountReason-error" message={shown("discountReason")} />
            </label>
          )}
        </div>
      </section>

      <section aria-labelledby="review" className={section}>
        <h2 id="review" className="text-xl font-semibold">5. Review</h2>
        {lines.length === 0 ? (
          <p className="text-sm text-muted">Add items to see the total.</p>
        ) : quote.isError ? (
          <p className="text-sm text-problem">Could not work out the total. Check the items and the discount.</p>
        ) : !quote.data ? (
          <p className="flex items-center gap-2 text-sm text-muted"><Spinner /> Working out the total…</p>
        ) : (
          <>
            <dl className={`grid max-w-xs grid-cols-[1fr_auto] gap-x-6 gap-y-1 text-sm ${quote.isFetching ? "opacity-60" : ""}`}>
              <dt className="text-muted">Items</dt>
              <dd className="text-right">{formatRupees(quote.data.itemsTotalPaise)}</dd>
              {quote.data.discountPaise > 0 && (
                <>
                  <dt className="text-muted">Discount</dt>
                  <dd className="text-right text-problem">−{formatRupees(quote.data.discountPaise)}</dd>
                </>
              )}
              <dt className="text-muted">Delivery</dt>
              <dd className="text-right">{quote.data.deliveryChargePaise === 0 ? "Free" : formatRupees(quote.data.deliveryChargePaise)}</dd>
              <dt className="font-semibold">Total</dt>
              <dd className="text-right font-semibold">{formatRupees(quote.data.totalPaise)}</dd>
            </dl>
            {quote.data.discountPaise > quote.data.itemsTotalPaise && (
              <p className="text-sm text-problem">The discount cannot be more than the items.</p>
            )}
            {warnings.length > 0 && (
              <ul className="flex flex-col gap-1 rounded-[8px] bg-[#fbf1dd] p-3 text-sm text-waiting">
                {warnings.map((w) => <li key={w}>{WARNINGS[w]}</li>)}
              </ul>
            )}
            {overridable && (
              <label className="flex min-h-11 items-center gap-2 text-sm">
                <input type="checkbox" checked={override} onChange={(e) => setOverride(e.target.checked)} />
                Enter the order anyway (stock is still checked)
              </label>
            )}
          </>
        )}
        {problems.length > 0 && (
          <ul role="alert" className="flex flex-col gap-1 text-sm text-problem">
            {problems.map((p) => <li key={p}>{p}</li>)}
          </ul>
        )}
        <button type="button" className={`${mainButton} self-start`} disabled={placing} onClick={place}>
          {placing && <Spinner />}
          Place order
        </button>
        <p className="text-sm text-muted">The order starts as confirmed, and its items are held at once.</p>
      </section>
    </div>
  );
}
