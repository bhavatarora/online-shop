"use client";

import Link from "next/link";
import { StatusBadge, statusText } from "@/features/ui/StatusBadge";
import type { Schemas } from "@/lib/api/client";
import { formatDate, formatDateTime, formatRupees } from "@/lib/format";
import { LoadOrder } from "./LoadOrder";
import { cancelText, paymentText } from "./order-text";
import { OrderActions } from "./OrderActions";
import { OrderAddress, OrderAmounts } from "./OrderParts";
import type { Order } from "./useOrders";

const REASON = { DEFECTIVE: "Defective", DAMAGED: "Damaged", WRONG_ITEM: "Wrong item" };
const REFUND = { REQUESTED: "being processed", PROCESSING: "being processed", FAILED: "being processed", SENT: "sent" };
const RETURN = { RECORDED: "recorded", APPROVED: "approved", RECEIVED: "item received", ACCEPTED: "accepted", REJECTED: "rejected" };

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="border-t border-line pt-4">
      <h2 className="mb-2 text-lg font-semibold">{title}</h2>
      {children}
    </section>
  );
}

function Details({ order, shop }: { order: Order; shop: Schemas["ShopInfo"] | null }) {
  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-sm"><Link href="/orders" className="text-brand hover:underline">My orders</Link></p>
          <h1 className="text-[28px] font-semibold">Order {order.orderNumber}</h1>
          <p className="text-muted">Placed {formatDateTime(order.placedAt)}</p>
        </div>
        <StatusBadge status={order.status} />
      </div>

      <OrderActions order={order} />

      <div className="grid gap-6 md:grid-cols-[1fr_320px]">
        <div className="flex min-w-0 flex-col gap-6">
          <Section title="Progress">
            <ol className="flex flex-col gap-3 border-l-2 border-brand-light pl-4">
              {order.timeline.map((t, i) => (
                <li key={i} className="relative">
                  <span className="absolute top-2 -left-[23px] size-3 rounded-full bg-brand" aria-hidden="true" />
                  <p className="font-medium">{statusText(t.status)}</p>
                  <p className="text-sm text-muted">{formatDateTime(t.at)}</p>
                </li>
              ))}
            </ol>
            {order.deliveredOn && <p className="mt-2 text-sm">Delivered on {formatDate(order.deliveredOn)}.</p>}
            {cancelText(order.cancelReason) && <p className="mt-2 text-sm text-muted">{cancelText(order.cancelReason)}</p>}
          </Section>

          {order.shipment?.courierName && (
            <Section title="Delivery">
              <p>{order.shipment.courierName}, tracking number <span className="font-medium">{order.shipment.trackingNumber}</span></p>
              {order.shipment.trackingUrl && (
                <a href={order.shipment.trackingUrl} target="_blank" rel="noopener noreferrer" className="text-brand hover:underline">Track the parcel</a>
              )}
            </Section>
          )}

          <Section title="Items">
            <ul className="flex flex-col gap-3">
              {order.items.map((i) => (
                <li key={i.id} className="flex justify-between gap-4">
                  <div className="min-w-0">
                    <p className="font-medium break-words">{i.name}</p>
                    <p className="text-sm text-muted">
                      {[i.size && `Size ${i.size}`, i.colour, `Qty ${i.quantity}`, `${formatRupees(i.unitPricePaise)} each`].filter(Boolean).join(" · ")}
                    </p>
                  </div>
                  <p>{formatRupees(i.unitPricePaise * i.quantity)}</p>
                </li>
              ))}
            </ul>
          </Section>

          {(order.returns.length > 0 || order.refunds.length > 0) && (
            <Section title="Returns and refunds">
              <ul className="flex flex-col gap-2 text-sm">
                {order.returns.map((r, i) => (
                  <li key={`r${i}`}>
                    Return ({REASON[r.reason]}), reported {formatDate(r.reportedOn)}: <span className="font-medium">{RETURN[r.status]}</span>
                    {r.rejectionReason && <span className="block text-muted">{r.rejectionReason}</span>}
                  </li>
                ))}
                {order.refunds.map((r, i) => (
                  <li key={`f${i}`}>
                    Refund of {formatRupees(r.amountPaise)}: <span className="font-medium">{REFUND[r.status]}</span>
                    {r.sentAt && <span className="text-muted"> on {formatDateTime(r.sentAt)}</span>}
                  </li>
                ))}
              </ul>
            </Section>
          )}

          <Section title="Returns policy">
            <p className="text-sm whitespace-pre-line">{order.returnPolicy.accepted ? order.returnPolicy.text : "Returns are not accepted for this order."}</p>
            {shop && (
              <p className="mt-1 text-sm break-words text-muted">
                To report a problem, contact us at {shop.email} or {shop.phone} with your order number.
              </p>
            )}
          </Section>
        </div>

        <aside className="flex h-fit flex-col gap-4 rounded-[8px] bg-grey p-4">
          <OrderAmounts order={order} />
          <div>
            <p className="font-medium">Payment</p>
            <p className="text-sm">{paymentText(order)}</p>
          </div>
          <div>
            <p className="font-medium">Delivery address</p>
            <OrderAddress address={order.address} />
          </div>
          <Link href={`/orders/${order.orderNumber}/receipt`} className="text-brand hover:underline">Receipt to print</Link>
        </aside>
      </div>
    </div>
  );
}

export function OrderView({ n, shop }: { n: string; shop: Schemas["ShopInfo"] | null }) {
  return <LoadOrder n={n}>{(order) => <Details order={order} shop={shop} />}</LoadOrder>;
}
