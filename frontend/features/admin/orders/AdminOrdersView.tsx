"use client";

import Link from "next/link";
import { useState } from "react";
import { formatDateTime, formatPhone, formatRupees } from "@/lib/format";
import { StatusBadge, statusText } from "@/features/ui/StatusBadge";
import { clickableRow, outlineButton, rowLink } from "@/features/ui/button";
import { SearchIcon } from "@/features/ui/icons";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { ATTENTION, attentionLabel, methodText, sourceText } from "./admin-order-text";
import { NO_FILTERS, useAdminOrders, useAttentionCounts, type AdminOrderRow, type OrderFilters } from "./useAdminOrders";

const STATUSES: AdminOrderRow["status"][] = [
  "AWAITING_PAYMENT", "AWAITING_CONFIRMATION", "CONFIRMED", "PACKED", "SHIPPED", "DELIVERED", "NOT_DELIVERED", "CANCELLED",
];
const select = "min-h-11 rounded-[8px] border border-line bg-page px-2";
const cell = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3";

function Flags({ row }: { row: AdminOrderRow }) {
  if (!row.highlighted && row.attention.length === 0) return null;
  return (
    <span className="mt-1 flex flex-wrap gap-1">
      {row.highlighted && (
        <span className="rounded-full bg-[#fbe9e7] px-2 text-xs font-medium text-problem">Refund decision overdue</span>
      )}
      {row.attention.map((a) => (
        <span key={a} className="rounded-full bg-[#fbf1dd] px-2 text-xs font-medium text-waiting">
          {attentionLabel(a)}
        </span>
      ))}
    </span>
  );
}

export function AdminOrdersView() {
  const [typed, setTyped] = useState("");
  const [filters, setFilters] = useState<OrderFilters>(NO_FILTERS);
  const [page, setPage] = useState(1);
  const { data, isPending, isError, isFetching } = useAdminOrders(filters, page);
  const counts = useAttentionCounts();

  // A new search or filter starts at page 1.
  const change = (next: Partial<OrderFilters>) => {
    setFilters({ ...filters, ...next });
    setPage(1);
  };
  const filtered = Object.values(filters).some(Boolean);

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-[28px] font-semibold">Orders</h1>
        <Link href="/admin/orders/new" className={outlineButton}>
          New WhatsApp or phone order
        </Link>
      </div>

      <section aria-label="Needing attention" className="flex flex-wrap gap-2">
        {ATTENTION.map((a) => {
          const on = filters.attention === a.key;
          const count = counts.data?.[a.key] ?? 0;
          return (
            <button
              key={a.key}
              type="button"
              aria-pressed={on}
              onClick={() => change({ attention: on ? "" : a.key })}
              className={`flex min-h-11 items-center gap-2 rounded-[8px] border px-3 ${on ? "border-brand bg-brand-light text-brand" : "border-line hover:border-brand"} ${count === 0 && !on ? "text-muted" : ""}`}
            >
              {a.label}
              <span className={`min-w-6 rounded-full px-1.5 text-center text-sm font-semibold ${count > 0 ? "bg-waiting text-white" : "bg-grey"}`}>
                {counts.isPending ? "…" : count}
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
            change({ q: typed.trim() });
          }}
        >
          <label htmlFor="order-search" className="sr-only">
            Search by order number, name or phone
          </label>
          <input id="order-search" type="search" value={typed} onChange={(e) => setTyped(e.target.value)}
            placeholder="Order number, name or phone"
            className="min-h-11 w-full min-w-0 rounded-l-[8px] border border-r-0 border-line px-3 focus:border-brand focus:outline-none" />
          <button type="submit" aria-label="Search"
            className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
            {isFetching && !isPending ? <Spinner /> : <SearchIcon className="size-5" />}
          </button>
        </form>
        <label className="flex flex-col text-sm">
          Status
          <select className={select} value={filters.status}
            onChange={(e) => change({ status: e.target.value as OrderFilters["status"] })}>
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
          <select className={select} value={filters.paymentMethod}
            onChange={(e) => change({ paymentMethod: e.target.value as OrderFilters["paymentMethod"] })}>
            <option value="">All</option>
            <option value="ONLINE">Online</option>
            <option value="COD">Cash on delivery</option>
            <option value="DIRECT">Direct</option>
          </select>
        </label>
        <label className="flex flex-col text-sm">
          Source
          <select className={select} value={filters.source}
            onChange={(e) => change({ source: e.target.value as OrderFilters["source"] })}>
            <option value="">All</option>
            <option value="WEBSITE">Website</option>
            <option value="WHATSAPP">WhatsApp</option>
            <option value="PHONE">Phone</option>
            <option value="OTHER">Other</option>
          </select>
        </label>
        {filtered && (
          <button type="button" className={outlineButton} onClick={() => { setTyped(""); setFilters(NO_FILTERS); setPage(1); }}>
            Clear filters
          </button>
        )}
      </div>

      {isPending && <Loading>Loading orders…</Loading>}
      {isError && <p className="text-problem">Could not load the orders. Please reload.</p>}
      {data && data.items.length === 0 && (
        <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">
          {filtered ? "No orders match these filters." : "No orders yet."}
        </p>
      )}
      {data && data.items.length > 0 && (
        <div className={isFetching ? "opacity-60" : ""}>
          <p className="mb-2 text-sm text-muted">
            {data.totalItems} {data.totalItems === 1 ? "order" : "orders"}
          </p>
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
              {data.items.map((r) => (
                <tr key={r.orderNumber} className={`${clickableRow} border-b border-line align-top ${r.highlighted ? "bg-[#fdf4f3]" : ""}`}>
                  <td className="py-2 pr-3">
                    <Link href={`/admin/orders/${r.orderNumber}`} className={rowLink}>
                      {r.orderNumber}
                    </Link>
                    {r.source !== "WEBSITE" && <span className="block text-xs text-muted">{sourceText(r.source)}</span>}
                  </td>
                  <td className="py-2 pr-3">{formatDateTime(r.placedAt)}</td>
                  <td className="py-2 pr-3">
                    {r.customerName}
                    <span className="block text-muted">
                      {formatPhone(r.phone)} · {r.city}
                    </span>
                  </td>
                  <td className="py-2 pr-3">
                    {r.firstItemName}
                    {r.itemCount > 1 && <span className="text-muted"> · {r.itemCount} items</span>}
                  </td>
                  <td className="py-2 pr-3">{methodText(r.paymentMethod)}</td>
                  <td className="py-2 pr-3">
                    <StatusBadge status={r.status} />
                    <Flags row={r} />
                  </td>
                  <td className="py-2 text-right font-semibold">{formatRupees(r.totalPaise)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <ul className="flex flex-col gap-3 md:hidden">
            {data.items.map((r) => (
              <li key={r.orderNumber}>
                <Link href={`/admin/orders/${r.orderNumber}`}
                  className={`block rounded-[8px] border p-3 hover:border-brand ${r.highlighted ? "border-problem" : "border-line"}`}>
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
                    {r.itemCount > 1 && ` · ${r.itemCount} items`}
                  </p>
                  <p className="mt-1 flex justify-between text-sm">
                    <span>{methodText(r.paymentMethod)}</span>
                    <span className="font-semibold">{formatRupees(r.totalPaise)}</span>
                  </p>
                  <Flags row={r} />
                </Link>
              </li>
            ))}
          </ul>
          {data.totalPages > 1 && (
            <nav aria-label="Pages" className="mt-6 flex items-center justify-center gap-2">
              <button type="button" className={`${cell} text-brand hover:bg-grey disabled:text-muted`} disabled={page <= 1}
                onClick={() => setPage(page - 1)}>
                Previous
              </button>
              <span className="text-sm text-muted">
                Page {data.page} of {data.totalPages}
              </span>
              <button type="button" className={`${cell} text-brand hover:bg-grey disabled:text-muted`}
                disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>
                Next
              </button>
            </nav>
          )}
        </div>
      )}
    </div>
  );
}
