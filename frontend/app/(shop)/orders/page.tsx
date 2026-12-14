import type { Metadata } from "next";
import Link from "next/link";
import { StatusBadge } from "@/features/ui/StatusBadge";
import { formatDateTime, formatRupees } from "@/lib/format";
import { sampleOrderRows } from "@/lib/sample-data";

export const metadata: Metadata = { title: "My orders", robots: { index: false } };

/** Order cards with status, newest first (page numbers once there are more than 20). */
export default function OrdersPage() {
  const rows = sampleOrderRows;
  return (
    <>
      <h1 className="mb-6 text-[28px] font-semibold">My orders</h1>
      {rows.length === 0 ? (
        <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
          <p className="text-lg font-medium">You have not ordered anything yet.</p>
          <Link href="/products" className="mt-2 inline-block text-brand hover:underline">
            Browse products
          </Link>
        </div>
      ) : (
        <ul className="flex flex-col gap-3">
          {rows.map((o) => (
            <li key={o.orderNumber}>
              <Link
                href={`/orders/${o.orderNumber}`}
                className="flex flex-col gap-2 rounded-[8px] border border-line p-4 hover:border-brand sm:flex-row sm:items-center sm:justify-between"
              >
                <div>
                  <p className="font-semibold">Order {o.orderNumber}</p>
                  <p className="text-sm text-muted">
                    {formatDateTime(o.placedAt)} · {o.paymentMethod === "COD" ? "Cash on delivery" : "Paid online"}
                  </p>
                  <p className="mt-1 text-sm">
                    {o.firstItemName}
                    {o.itemCount > 1 && <span className="text-muted"> and {o.itemCount - 1} more</span>}
                  </p>
                </div>
                <div className="flex items-center justify-between gap-4 sm:flex-col sm:items-end">
                  <StatusBadge status={o.status} />
                  <p className="font-semibold">{formatRupees(o.totalPaise)}</p>
                </div>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
