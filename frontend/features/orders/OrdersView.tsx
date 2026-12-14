"use client";

import Link from "next/link";
import { useState } from "react";
import { Loading } from "@/features/ui/Spinner";
import { StatusBadge } from "@/features/ui/StatusBadge";
import { formatDateTime, formatRupees } from "@/lib/format";
import { itemsText } from "./order-text";
import { useOrders } from "./useOrders";

const pageButton = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3 text-brand hover:bg-grey disabled:text-muted";
const METHOD = { ONLINE: "Online payment", COD: "Cash on delivery", DIRECT: "Paid directly" };

export function OrdersView() {
  const [page, setPage] = useState(1);
  const { data, isPending, isError, isPlaceholderData } = useOrders(page);
  if (isPending) return <Loading>Loading your orders…</Loading>;
  if (isError) return <p role="alert" className="text-problem">Could not load your orders. Please reload the page.</p>;
  if (data.totalItems === 0) {
    return (
      <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
        <p className="text-lg font-medium">You have not ordered anything yet.</p>
        <Link href="/products" className="mt-2 inline-block text-brand hover:underline">Browse products</Link>
      </div>
    );
  }
  return (
    <div className={isPlaceholderData ? "opacity-60" : ""}>
      <ul className="flex flex-col gap-3">
        {data.items.map((o) => (
          <li key={o.orderNumber}>
            <Link href={`/orders/${o.orderNumber}`} className="flex flex-col gap-2 rounded-[8px] border border-line p-4 hover:border-brand sm:flex-row sm:items-center sm:justify-between">
              <div className="min-w-0">
                <p className="font-semibold">Order {o.orderNumber}</p>
                <p className="text-sm text-muted">{formatDateTime(o.placedAt)} · {METHOD[o.paymentMethod]}</p>
                <p className="mt-1 text-sm break-words">{itemsText(o)}</p>
              </div>
              <div className="flex shrink-0 items-center justify-between gap-4 sm:flex-col sm:items-end">
                <StatusBadge status={o.status} />
                <p className="font-semibold">{formatRupees(o.totalPaise)}</p>
              </div>
            </Link>
          </li>
        ))}
      </ul>
      {data.totalPages > 1 && (
        <nav aria-label="Pages" className="mt-6 flex items-center justify-center gap-2">
          <button type="button" className={pageButton} disabled={page <= 1} onClick={() => setPage(page - 1)}>Previous</button>
          <span className="text-sm text-muted">Page {data.page} of {data.totalPages}</span>
          <button type="button" className={pageButton} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
        </nav>
      )}
    </div>
  );
}
