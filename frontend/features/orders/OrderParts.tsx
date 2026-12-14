import { formatRupees } from "@/lib/format";
import { stateName } from "@/lib/indian-states";
import type { Order } from "./useOrders";

export function OrderAmounts({ order }: { order: Order }) {
  return (
    <dl className="flex flex-col gap-1">
      <div className="flex justify-between"><dt>Items</dt><dd>{formatRupees(order.itemsTotalPaise)}</dd></div>
      {order.discountPaise > 0 && (
        <div className="flex justify-between text-problem"><dt>Discount</dt><dd>{formatRupees(-order.discountPaise)}</dd></div>
      )}
      <div className="flex justify-between"><dt>Delivery</dt><dd>{order.deliveryChargePaise === 0 ? "Free" : formatRupees(order.deliveryChargePaise)}</dd></div>
      <div className="flex justify-between border-t border-line pt-1 text-lg font-semibold"><dt>Total</dt><dd>{formatRupees(order.totalPaise)}</dd></div>
    </dl>
  );
}

export function OrderAddress({ address: a }: { address: Order["address"] }) {
  return (
    <p className="text-sm break-words">
      {a.recipientName}
      <br />
      {[a.line1, a.line2, a.landmark].filter(Boolean).join(", ")}
      <br />
      {a.city}, {stateName(a.state)} {a.pinCode}
    </p>
  );
}
