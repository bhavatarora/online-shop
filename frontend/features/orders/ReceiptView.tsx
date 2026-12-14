"use client";

import Link from "next/link";
import { outlineButton } from "@/features/ui/button";
import { statusText } from "@/features/ui/StatusBadge";
import type { Schemas } from "@/lib/api/client";
import { formatDateTime, formatRupees } from "@/lib/format";
import { LoadOrder } from "./LoadOrder";
import { paymentText } from "./order-text";
import { OrderAddress, OrderAmounts } from "./OrderParts";

/** A plain receipt. It is not a tax invoice, and does not call itself one. */
export function ReceiptView({ n, shop }: { n: string; shop: Schemas["ShopInfo"] | null }) {
  return (
    <LoadOrder n={n}>
      {(order) => (
        <article className="mx-auto flex max-w-2xl flex-col gap-6">
          <div className="flex flex-wrap items-center justify-between gap-3 print:hidden">
            <Link href={`/orders/${order.orderNumber}`} className="text-brand hover:underline">Back to the order</Link>
            <button type="button" className={outlineButton} onClick={() => window.print()}>Print</button>
          </div>
          <header className="flex flex-wrap justify-between gap-6">
            <div>
              <h1 className="text-[28px] font-semibold">Receipt</h1>
              <p>Order {order.orderNumber}</p>
              <p className="text-sm text-muted">{formatDateTime(order.placedAt)}</p>
            </div>
            {shop && (
              <div className="max-w-xs text-sm break-words">
                <p className="text-base font-semibold">{shop.name}</p>
                <p>{shop.address}</p>
                <p>{shop.email}</p>
                <p>{shop.phone}</p>
              </div>
            )}
          </header>
          <div>
            <p className="font-medium">Delivered to</p>
            <OrderAddress address={order.address} />
          </div>
          <table className="w-full border-collapse text-sm">
            <thead>
              <tr className="border-b border-ink text-left">
                <th className="py-2 pr-3 font-medium">Item</th>
                <th className="py-2 pr-3 text-right font-medium">Price</th>
                <th className="py-2 pr-3 text-right font-medium">Qty</th>
                <th className="py-2 text-right font-medium">Amount</th>
              </tr>
            </thead>
            <tbody>
              {order.items.map((i) => (
                <tr key={i.id} className="border-b border-line align-top">
                  <td className="py-2 pr-3 break-words">
                    {i.name}
                    <span className="block text-muted">{[i.size && `Size ${i.size}`, i.colour].filter(Boolean).join(" · ")}</span>
                  </td>
                  <td className="py-2 pr-3 text-right">{formatRupees(i.unitPricePaise)}</td>
                  <td className="py-2 pr-3 text-right">{i.quantity}</td>
                  <td className="py-2 text-right">{formatRupees(i.unitPricePaise * i.quantity)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="ml-auto w-full max-w-xs"><OrderAmounts order={order} /></div>
          <p className="text-sm">
            Payment: {paymentText(order)}
            <br />
            Order status: {statusText(order.status)}
          </p>
        </article>
      )}
    </LoadOrder>
  );
}
