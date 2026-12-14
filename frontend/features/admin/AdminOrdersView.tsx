"use client";

import { useState } from "react";
import type { AdminOrderRow, Attention, OrderStatus } from "@/lib/types";
import { formatDateTime, formatRupees } from "@/lib/format";
import { StatusBadge, statusText } from "@/features/ui/StatusBadge";
import { outlineButton } from "@/features/ui/button";
import { SearchIcon } from "@/features/ui/icons";

const ATTENTION: { key: Attention; label: string }[] = [
  { key: "CONFIRM_COD", label: "Confirm COD" },
  { key: "TO_PACK", label: "To pack" },
  { key: "TO_SHIP", label: "To ship" },
  { key: "NOT_DELIVERED", label: "Not delivered" },
  { key: "REFUND", label: "Refunds" },
  { key: "RETURN", label: "Returns" },
  { key: "MESSAGE_FAILED", label: "Failed messages" },
];

const STATUSES: OrderStatus[] = ["AWAITING_PAYMENT", "AWAITING_CONFIRMATION", "CONFIRMED", "PACKED", "SHIPPED", "DELIVERED", "NOT_DELIVERED", "CANCELLED"];
const select = "min-h-11 rounded-[8px] border border-line bg-page px-2";

/** Counts needing attention as filter buttons, search, filters and the order table. */
export function AdminOrdersView({ rows, counts }: { rows: AdminOrderRow[]; counts: Record<Attention, number> }) {
  const [attention, setAttention] = useState<Attention | null>(null);
  const [typed, setTyped] = useState("");
  const [q, setQ] = useState("");
  const [status, setStatus] = useState("");
  const [method, setMethod] = useState("");
  const [source, setSource] = useState("");

  const words = q.trim().toLowerCase();
  const shown = rows.filter(
    (r) =>
      (!attention || r.attention.includes(attention)) &&
      (!status || r.status === status) &&
      (!method || r.paymentMethod === method) &&
      (!source || r.source === source) &&
      (!words || r.orderNumber.includes(words) || r.customerName.toLowerCase().includes(words) || r.phone.includes(words.replace(/\s/g, ""))),
  );

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-[28px] font-semibold">Orders</h1>
        <span className="text-sm text-muted" title="Comes in session 14">
          New WhatsApp or phone order: comes later
        </span>
      </div>

      <section aria-label="Needing attention" className="flex flex-wrap gap-2">
        {ATTENTION.map((a) => {
          const on = attention === a.key;
          return (
            <button
              key={a.key}
              type="button"
              aria-pressed={on}
              onClick={() => setAttention(on ? null : a.key)}
              className={`flex min-h-11 items-center gap-2 rounded-[8px] border px-3 ${on ? "border-brand bg-brand-light text-brand" : "border-line hover:border-brand"} ${counts[a.key] === 0 && !on ? "text-muted" : ""}`}
            >
              {a.label}
              <span className={`min-w-6 rounded-full px-1.5 text-center text-sm font-semibold ${counts[a.key] > 0 ? "bg-waiting text-white" : "bg-grey"}`}>
                {counts[a.key]}
              </span>
            </button>
          );
        })}
      </section>

      <div className="flex flex-wrap items-end gap-3">
        <form
          role="search"
          className="flex w-full sm:w-80"
          onSubmit={(e) => {
            e.preventDefault();
            setQ(typed);
          }}
        >
          <label htmlFor="order-search" className="sr-only">
            Search by order number, name or phone
          </label>
          <input id="order-search" type="search" value={typed} onChange={(e) => setTyped(e.target.value)} placeholder="Order number, name or phone" className="min-h-11 w-full min-w-0 rounded-l-[8px] border border-r-0 border-line px-3 focus:border-brand focus:outline-none" />
          <button type="submit" aria-label="Search" className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
            <SearchIcon className="size-5" />
          </button>
        </form>
        <label className="flex flex-col text-sm">
          Status
          <select className={select} value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="">All</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {statusText(s)}
              </option>
            ))}
          </select>
        </label>
        <label className="flex flex-col text-sm">
          Payment
          <select className={select} value={method} onChange={(e) => setMethod(e.target.value)}>
            <option value="">All</option>
            <option value="ONLINE">Online</option>
            <option value="COD">Cash on delivery</option>
            <option value="DIRECT">Direct</option>
          </select>
        </label>
        <label className="flex flex-col text-sm">
          Source
          <select className={select} value={source} onChange={(e) => setSource(e.target.value)}>
            <option value="">All</option>
            <option value="WEBSITE">Website</option>
            <option value="WHATSAPP">WhatsApp</option>
            <option value="PHONE">Phone</option>
            <option value="OTHER">Other</option>
          </select>
        </label>
        {(attention || q || status || method || source) && (
          <button type="button" className={outlineButton} onClick={() => { setAttention(null); setTyped(""); setQ(""); setStatus(""); setMethod(""); setSource(""); }}>
            Clear filters
          </button>
        )}
      </div>

      {shown.length === 0 ? (
        <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">No orders match these filters.</p>
      ) : (
        <>
          {/* Computer: dense table. Phone: cards. */}
          <table className="hidden w-full border-collapse text-sm md:table">
            <thead>
              <tr className="border-b border-line text-left text-muted">
                <th className="py-2 pr-3 font-medium">Order</th>
                <th className="py-2 pr-3 font-medium">Placed</th>
                <th className="py-2 pr-3 font-medium">Customer</th>
                <th className="py-2 pr-3 font-medium">Items</th>
                <th className="py-2 pr-3 font-medium">Payment</th>
                <th className="py-2 pr-3 font-medium">Status</th>
                <th className="py-2 text-right font-medium">Total</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((r) => (
                <tr key={r.orderNumber} className="border-b border-line align-top hover:bg-grey">
                  <td className="py-2 pr-3 font-medium">
                    {r.orderNumber}
                    {r.source !== "WEBSITE" && <span className="block text-xs text-muted">{r.source === "WHATSAPP" ? "WhatsApp" : r.source.toLowerCase()}</span>}
                  </td>
                  <td className="py-2 pr-3">{formatDateTime(r.placedAt)}</td>
                  <td className="py-2 pr-3">
                    {r.customerName}
                    <span className="block text-muted">
                      {r.phone} · {r.city}
                    </span>
                  </td>
                  <td className="py-2 pr-3">
                    {r.firstItemName}
                    {r.itemCount > 1 && <span className="text-muted"> +{r.itemCount - 1}</span>}
                  </td>
                  <td className="py-2 pr-3">{r.paymentMethod === "COD" ? "COD" : r.paymentMethod === "ONLINE" ? "Online" : "Direct"}</td>
                  <td className="py-2 pr-3">
                    <StatusBadge status={r.status} />
                  </td>
                  <td className="py-2 text-right font-semibold">{formatRupees(r.totalPaise)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <ul className="flex flex-col gap-3 md:hidden">
            {shown.map((r) => (
              <li key={r.orderNumber} className="rounded-[8px] border border-line p-3">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-semibold">{r.orderNumber}</p>
                    <p className="text-sm text-muted">{formatDateTime(r.placedAt)}</p>
                  </div>
                  <StatusBadge status={r.status} />
                </div>
                <p className="mt-2 text-sm">
                  {r.customerName} · {r.city}
                </p>
                <p className="text-sm text-muted">
                  {r.firstItemName}
                  {r.itemCount > 1 && ` +${r.itemCount - 1}`}
                </p>
                <p className="mt-1 flex justify-between text-sm">
                  <span>{r.paymentMethod === "COD" ? "Cash on delivery" : r.paymentMethod === "ONLINE" ? "Online" : "Direct"}</span>
                  <span className="font-semibold">{formatRupees(r.totalPaise)}</span>
                </p>
              </li>
            ))}
          </ul>
        </>
      )}
      <p className="text-sm text-muted">Order details for admins come in session 13.</p>
    </div>
  );
}
