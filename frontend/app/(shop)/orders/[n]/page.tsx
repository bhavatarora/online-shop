import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { OrderActions } from "@/features/orders/OrderActions";
import { StatusBadge, statusText } from "@/features/ui/StatusBadge";
import { formatDate, formatDateTime, formatRupees } from "@/lib/format";
import { findSampleOrder, sampleOrders, sampleShop } from "@/lib/sample-data";
import { stateName } from "@/lib/indian-states";

export function generateStaticParams() {
  return sampleOrders.map((o) => ({ n: o.orderNumber }));
}

export const metadata: Metadata = { title: "Order details", robots: { index: false } };

const PAYMENT_TEXT: Record<string, string> = {
  PENDING: "Not paid yet",
  PAID: "Paid",
  NOT_COMPLETED: "Payment not completed",
  COLLECTED: "Paid to the courier",
  RECEIVED: "Paid to the courier",
  NOT_COLLECTED: "Not paid",
};
const REASON_TEXT: Record<string, string> = { DEFECTIVE: "Defective", DAMAGED: "Damaged", WRONG_ITEM: "Wrong item" };
const STATUS_WORDS: Record<string, string> = {
  REQUESTED: "Being processed",
  PROCESSING: "Being processed",
  SENT: "Sent",
  FAILED: "Being processed",
  RECORDED: "Recorded",
  APPROVED: "Approved",
  RECEIVED: "Item received",
  ACCEPTED: "Accepted",
  REJECTED: "Rejected",
};

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="border-t border-line pt-4">
      <h2 className="mb-2 text-lg font-semibold">{title}</h2>
      {children}
    </section>
  );
}

/** Timeline, items, amounts, address, payment, courier link, refunds and returns, return policy, actions. */
async function OrderContent({ params }: { params: PageProps<"/orders/[n]">["params"] }) {
  const { n } = await params;
  const order = findSampleOrder(n);
  if (!order) notFound();
  const a = order.address;

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-sm">
            <Link href="/orders" className="text-brand hover:underline">
              My orders
            </Link>
          </p>
          <h1 className="text-[28px] font-semibold">Order {order.orderNumber}</h1>
          <p className="text-muted">Placed {formatDateTime(order.placedAt)}</p>
        </div>
        <StatusBadge status={order.status} />
      </div>

      <OrderActions actions={order.allowedActions} expiresAt={order.expiresAt} />

      <div className="grid gap-6 md:grid-cols-[1fr_320px]">
        <div className="flex flex-col gap-6">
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
            {order.cancelReason && <p className="mt-2 text-sm text-muted">Cancelled {order.cancelReason === "BY_CUSTOMER" ? "by you" : ""}.</p>}
          </Section>

          {order.shipment && (
            <Section title="Delivery">
              <p>
                {order.shipment.courierName}, tracking number <span className="font-medium">{order.shipment.trackingNumber}</span>
              </p>
              {order.shipment.trackingUrl && (
                <a href={order.shipment.trackingUrl} target="_blank" rel="noopener noreferrer" className="text-brand hover:underline">
                  Track the parcel
                </a>
              )}
            </Section>
          )}

          <Section title="Items">
            <ul className="flex flex-col gap-3">
              {order.items.map((i) => (
                <li key={i.id} className="flex justify-between gap-4">
                  <div>
                    <p className="font-medium">{i.name}</p>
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
                    Return ({REASON_TEXT[r.reason]}) reported {formatDate(r.reportedOn)}: <span className="font-medium">{STATUS_WORDS[r.status]}</span>
                    {r.rejectionReason && <span className="block text-muted">{r.rejectionReason}</span>}
                  </li>
                ))}
                {order.refunds.map((r, i) => (
                  <li key={`f${i}`}>
                    Refund of {formatRupees(r.amountPaise)}: <span className="font-medium">{STATUS_WORDS[r.status]}</span>
                    {r.sentAt && <span className="text-muted"> on {formatDateTime(r.sentAt)}</span>}
                  </li>
                ))}
              </ul>
            </Section>
          )}

          <Section title="Returns policy">
            <p className="text-sm">{order.returnPolicy.text}</p>
            <p className="mt-1 text-sm text-muted">
              To report a problem, contact us at {sampleShop.email} or {sampleShop.phone} with your order number.
            </p>
          </Section>
        </div>

        <aside className="flex h-fit flex-col gap-4 rounded-[8px] bg-grey p-4">
          <dl className="flex flex-col gap-1">
            <div className="flex justify-between">
              <dt>Items</dt>
              <dd>{formatRupees(order.itemsTotalPaise)}</dd>
            </div>
            {order.discountPaise > 0 && (
              <div className="flex justify-between text-problem">
                <dt>Discount</dt>
                <dd>{formatRupees(-order.discountPaise)}</dd>
              </div>
            )}
            <div className="flex justify-between">
              <dt>Delivery</dt>
              <dd>{order.deliveryChargePaise === 0 ? "Free" : formatRupees(order.deliveryChargePaise)}</dd>
            </div>
            <div className="flex justify-between border-t border-line pt-1 text-lg font-semibold">
              <dt>Total</dt>
              <dd>{formatRupees(order.totalPaise)}</dd>
            </div>
          </dl>
          <div>
            <p className="font-medium">Payment</p>
            <p className="text-sm">
              {order.paymentMethod === "COD" ? "Cash on delivery" : "Online"}: {PAYMENT_TEXT[order.paymentStatus] ?? order.paymentStatus}
            </p>
          </div>
          <div>
            <p className="font-medium">Delivery address</p>
            <p className="text-sm">
              {a.recipientName}
              <br />
              {a.line1}
              {a.line2 && `, ${a.line2}`}
              {a.landmark && `, ${a.landmark}`}
              <br />
              {a.city}, {stateName(a.state)} {a.pinCode}
            </p>
          </div>
          <p className="text-sm text-muted" title="The receipt page comes in session 12">
            Receipt (printable): comes later
          </p>
        </aside>
      </div>
    </div>
  );
}

export default function OrderPage({ params }: PageProps<"/orders/[n]">) {
  return (
    <Suspense fallback={<p className="text-muted">Loading the order…</p>}>
      <OrderContent params={params} />
    </Suspense>
  );
}
