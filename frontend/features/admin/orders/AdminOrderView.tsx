"use client";

import Link from "next/link";
import { ApiFailure } from "@/features/account/useAccount";
import { StatusBadge, statusText } from "@/features/ui/StatusBadge";
import { Loading } from "@/features/ui/Spinner";
import { INDIAN_STATES } from "@/lib/indian-states";
import { formatDate, formatDateTime, formatPhone, formatRupees } from "@/lib/format";
import {
  attentionLabel, cancelReasonText, methodText, parcelText, paymentStatusText, refundReasonText, refundStatusText,
  returnReasonText, returnStatusText, sourceText,
} from "./admin-order-text";
import { PaymentActions, RefundActions, ReturnActions } from "./MoneyActions";
import { NoteForm, OrderSteps } from "./OrderSteps";
import { useAdminOrder, type AdminOrder } from "./useAdminOrders";

const box = "rounded-[8px] border border-line p-4";
const h2 = "mb-3 text-xl font-semibold";

function Section({ id, title, children }: { id: string; title: string; children: React.ReactNode }) {
  return (
    <section aria-labelledby={id}>
      <h2 id={id} className={h2}>
        {title}
      </h2>
      {children}
    </section>
  );
}

export function AdminOrderView({ number }: { number: string }) {
  const { data: o, isPending, isError, error } = useAdminOrder(number);

  if (isPending) return <Loading>Loading the order…</Loading>;
  if (isError || !o) {
    const notFound = error instanceof ApiFailure && error.error?.code === "NOT_FOUND";
    return <p className="text-problem">{notFound ? `There is no order ${number}.` : "Could not load the order. Please reload."}</p>;
  }

  return (
    <div className="flex max-w-4xl flex-col gap-8">
      <p className="text-sm">
        <Link href="/admin/orders" className="text-brand hover:underline">
          Orders
        </Link>
      </p>

      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="text-[28px] font-semibold">Order {o.orderNumber}</h1>
          <StatusBadge status={o.status} />
        </div>
        <p className="text-sm text-muted">
          Placed {formatDateTime(o.placedAt)} · {sourceText(o.source)} · {methodText(o.paymentMethod)}
          {o.campaignSource && ` · came from ${o.campaignSource}`}
        </p>
        {o.cancelReason && <p className="text-sm">{cancelReasonText(o.cancelReason)}.</p>}
        {o.expiresAt && <p className="text-sm text-waiting">Cancelled automatically at {formatDateTime(o.expiresAt)} unless {o.status === "AWAITING_PAYMENT" ? "paid" : "confirmed"}.</p>}
        {o.deliveredOn && <p className="text-sm">Delivered on {formatDate(o.deliveredOn)}.</p>}
        {o.notDeliveredAt && <p className="text-sm">Not delivered since {formatDateTime(o.notDeliveredAt)}{o.restocked && "; good items are back in stock"}.</p>}
        {o.highlighted && (
          <p role="status" className="rounded-[8px] bg-[#fbe9e7] px-3 py-2 text-sm text-problem">
            Paid, not delivered for more than 7 days, and not refunded yet. Decide whether to send it again or refund.
          </p>
        )}
        {o.attention.length > 0 && (
          <p className="flex flex-wrap gap-1">
            {o.attention.map((a) => (
              <span key={a} className="rounded-full bg-[#fbf1dd] px-2 text-xs font-medium text-waiting">
                {attentionLabel(a)}
              </span>
            ))}
          </p>
        )}
      </div>

      <Section id="next" title="Next steps">
        <OrderSteps order={o} />
      </Section>

      <div className="grid gap-4 md:grid-cols-2">
        <section aria-labelledby="customer" className={box}>
          <h2 id="customer" className="mb-2 font-semibold">
            Customer
          </h2>
          <p>
            <Link href={`/admin/customers/${o.customer.accountId}`} className="text-brand hover:underline">
              {o.customer.name || "(no name)"}
            </Link>
          </p>
          {o.customer.phone && <p className="text-sm">{formatPhone(o.customer.phone)}</p>}
          {o.customer.email && <p className="text-sm text-muted">{o.customer.email}</p>}
        </section>
        <section aria-labelledby="address" className={box}>
          <h2 id="address" className="mb-2 font-semibold">
            Delivery address
          </h2>
          <Address order={o} />
        </section>
      </div>

      <Section id="items" title="Items">
        <Items order={o} />
      </Section>

      <Section id="payments" title="Payments">
        {o.payments.length === 0 ? (
          <p className="text-muted">No payments.</p>
        ) : (
          <ul className="flex flex-col gap-2">
            {o.payments.map((p) => (
              <li key={p.id} className={`${box} text-sm`}>
                <p className="flex flex-wrap justify-between gap-2">
                  <span className="font-medium">
                    {methodText(p.method)}: {paymentStatusText(p.status)}
                    {!p.counts && <span className="font-normal text-muted"> (earlier or extra attempt)</span>}
                  </span>
                  <span className="font-semibold">{formatRupees(p.amountPaise)}</span>
                </p>
                <p className="text-muted">
                  Started {formatDateTime(p.createdAt)}
                  {p.paidAt && ` · paid ${formatDateTime(p.paidAt)}`}
                  {p.receivedAt && ` · received ${formatDateTime(p.receivedAt)}`}
                  {p.reference && ` · reference ${p.reference}`}
                  {p.refundedPaise > 0 && ` · ${formatRupees(p.refundedPaise)} refunded`}
                </p>
                <PaymentActions order={o} payment={p} />
              </li>
            ))}
          </ul>
        )}
      </Section>

      <Section id="parcels" title="Parcels">
        {o.shipments.length === 0 ? (
          <p className="text-muted">No parcel booked yet.</p>
        ) : (
          <ul className="flex flex-col gap-2">
            {o.shipments.map((s) => (
              <li key={s.id} className={`${box} text-sm`}>
                <p className="font-medium">
                  {parcelText(s.status)}
                  {s.courierName && ` · ${s.courierName}`}
                  {s.trackingNumber && ` · ${s.trackingNumber}`}
                </p>
                <p className="text-muted">
                  Booked {formatDateTime(s.createdAt)}
                  {s.pickedUpAt && ` · picked up ${formatDateTime(s.pickedUpAt)}`}
                  {s.deliveredOn && ` · delivered ${formatDate(s.deliveredOn)}`}
                </p>
                {s.trackingUrl && (
                  <a href={s.trackingUrl} target="_blank" rel="noopener noreferrer" className="text-brand hover:underline">
                    Track the parcel
                  </a>
                )}
              </li>
            ))}
          </ul>
        )}
      </Section>

      {o.refunds.length > 0 && (
        <Section id="refunds" title="Refunds">
          <ul className="flex flex-col gap-2">
            {o.refunds.map((r) => (
              <li key={r.id} className={`${box} text-sm`}>
                <p className="flex flex-wrap justify-between gap-2">
                  <span className="font-medium">
                    {refundReasonText(r.reason)}: {refundStatusText(r.status)}
                  </span>
                  <span className="font-semibold">{formatRupees(r.amountPaise)}</span>
                </p>
                <p className="text-muted">
                  {r.method === "MANUAL" ? "By bank transfer" : "Through the payment provider"} · asked {formatDateTime(r.createdAt)}
                  {r.approvedByName && ` by ${r.approvedByName}`}
                  {r.attempts > 0 && ` · ${r.attempts} ${r.attempts === 1 ? "attempt" : "attempts"}`}
                  {r.sentAt && ` · sent ${formatDateTime(r.sentAt)}`}
                  {r.transferReference && ` · reference ${r.transferReference}`}
                </p>
                {r.failureReason && <p className="text-problem">{r.failureReason}</p>}
                <RefundActions order={o} refund={r} />
              </li>
            ))}
          </ul>
        </Section>
      )}

      {o.returns.length > 0 && (
        <Section id="returns" title="Returns">
          <ul className="flex flex-col gap-2">
            {o.returns.map((r) => (
              <li key={r.id} className={`${box} text-sm`}>
                <p className="font-medium">
                  {returnReasonText(r.reason)} · {returnStatusText(r.status)}
                </p>
                <p className="text-muted">Reported {formatDate(r.reportedOn)}</p>
                <ul className="my-1">
                  {r.items.map((l) => {
                    const item = o.items.find((i) => i.id === l.orderItemId);
                    return (
                      <li key={l.orderItemId}>
                        {l.quantity} × {item?.name}
                        {item && (item.size || item.colour) && (
                          <span className="text-muted"> · {[item.size, item.colour].filter(Boolean).join(", ")}</span>
                        )}
                      </li>
                    );
                  })}
                </ul>
                {r.description && <p>{r.description}</p>}
                {r.rejectionReason && <p className="text-problem">Rejected: {r.rejectionReason}</p>}
                <ReturnActions order={o} ret={r} />
              </li>
            ))}
          </ul>
        </Section>
      )}

      {o.messages.length > 0 && (
        <Section id="messages" title="Messages">
          <ul className="flex flex-col gap-2">
            {o.messages.map((m) => (
              <li key={m.id} className={`${box} text-sm`}>
                <p className="font-medium">
                  {m.type} to {m.recipient} · {m.status.toLowerCase()}
                </p>
                <p className="text-muted">
                  {formatDateTime(m.createdAt)} · {m.attempts} {m.attempts === 1 ? "attempt" : "attempts"}
                  {m.sentAt && ` · sent ${formatDateTime(m.sentAt)}`}
                </p>
                {m.lastError && <p className="text-problem">{m.lastError}</p>}
              </li>
            ))}
          </ul>
        </Section>
      )}

      <Section id="history" title="History and notes">
        <ol className="mb-4 flex flex-col gap-3 border-l-2 border-brand-light pl-4">
          {o.history.map((h, i) => (
            <li key={i}>
              <p className="font-medium">
                {h.oldStatus === h.newStatus ? "Note" : statusText(h.newStatus)}
              </p>
              <p className="text-sm text-muted">
                {formatDateTime(h.at)} · by {h.actorName}
              </p>
              {h.note && <p className="text-sm whitespace-pre-line">{h.note}</p>}
            </li>
          ))}
        </ol>
        <NoteForm order={o} />
      </Section>
    </div>
  );
}

function Address({ order: o }: { order: AdminOrder }) {
  const a = o.address;
  const state = INDIAN_STATES.find((s) => s.code === a.state)?.name ?? a.state;
  return (
    <address className="text-sm not-italic">
      {a.recipientName}
      <br />
      {formatPhone(a.phone)}
      <br />
      {a.line1}
      {a.line2 && (
        <>
          <br />
          {a.line2}
        </>
      )}
      {a.landmark && (
        <>
          <br />
          Near {a.landmark}
        </>
      )}
      <br />
      {a.city}, {state} {a.pinCode}
    </address>
  );
}

function Items({ order: o }: { order: AdminOrder }) {
  return (
    <div className="flex flex-col gap-3">
      <ul className="flex flex-col divide-y divide-line rounded-[8px] border border-line">
        {o.items.map((i) => (
          <li key={i.id} className="flex flex-wrap justify-between gap-2 p-3 text-sm">
            <span>
              <span className="font-medium">{i.name}</span>
              {(i.size || i.colour) && <span className="text-muted"> · {[i.size, i.colour].filter(Boolean).join(", ")}</span>}
              {i.sku && <span className="block text-xs text-muted">SKU {i.sku}</span>}
            </span>
            <span>
              {i.quantity} × {formatRupees(i.unitPricePaise)}
              {i.mrpPaise > i.unitPricePaise && <span className="ml-1 text-muted line-through">{formatRupees(i.mrpPaise)}</span>}
              <span className="ml-3 font-semibold">{formatRupees(i.quantity * i.unitPricePaise)}</span>
            </span>
          </li>
        ))}
      </ul>
      <dl className="ml-auto grid w-full max-w-xs grid-cols-[1fr_auto] gap-x-6 gap-y-1 text-sm">
        <dt className="text-muted">Items</dt>
        <dd className="text-right">{formatRupees(o.itemsTotalPaise)}</dd>
        {o.discountPaise > 0 && (
          <>
            <dt className="text-muted">Discount{o.discountReason && ` (${o.discountReason})`}</dt>
            <dd className="text-right text-problem">−{formatRupees(o.discountPaise)}</dd>
          </>
        )}
        <dt className="text-muted">Delivery</dt>
        <dd className="text-right">{o.deliveryChargePaise === 0 ? "Free" : formatRupees(o.deliveryChargePaise)}</dd>
        <dt className="font-semibold">Total</dt>
        <dd className="text-right font-semibold">{formatRupees(o.totalPaise)}</dd>
      </dl>
    </div>
  );
}
