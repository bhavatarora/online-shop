"use client";

import { useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useEffect, useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { mainButton, outlineButton } from "@/features/ui/button";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { formatRupees } from "@/lib/format";
import { cancelText, resultOf } from "./order-text";
import { PayAgain } from "./OrderActions";
import { useOrder, useOrderActions, type Order } from "./useOrders";

const ASK_FOR = 30_000;

function Box({ tone, title, children }: { tone: "good" | "waiting" | "problem"; title: string; children: React.ReactNode }) {
  const colour = { good: "bg-brand-light", waiting: "bg-[#fbf1dd]", problem: "bg-[#fbe9e7]" }[tone];
  return (
    <div role="status" className={`mx-auto flex max-w-xl flex-col gap-3 rounded-[8px] p-6 ${colour}`}>
      <h1 className="text-2xl font-semibold">{title}</h1>
      {children}
    </div>
  );
}

function Result({ order, gaveUp }: { order: Order; gaveUp: boolean }) {
  const see = <Link href={`/orders/${order.orderNumber}`} className={outlineButton}>See the order</Link>;
  const number = <>Order <strong>{order.orderNumber}</strong>, {formatRupees(order.totalPaise)}.</>;
  switch (resultOf(order)) {
    case "confirmed":
      return (
        <Box tone="good" title="Thank you, your order is confirmed">
          <p>{number} We have received your payment and will pack your order soon.</p>
          <div className="flex flex-wrap gap-3">{see}<Link href="/products" className={outlineButton}>Continue shopping</Link></div>
        </Box>
      );
    case "received":
      return (
        <Box tone="good" title="Thank you, we have received your order">
          <p>{number} We will contact you soon to confirm it. You pay the courier when the parcel arrives.</p>
          <div className="flex flex-wrap gap-3">{see}<Link href="/products" className={outlineButton}>Continue shopping</Link></div>
        </Box>
      );
    case "failed":
      return (
        <Box tone="problem" title="The payment was not completed">
          <p>{number} Nothing is lost: you can try again.</p>
          {order.allowedActions.includes("pay") ? <PayAgain order={order}>{see}</PayAgain> : <div>{see}</div>}
        </Box>
      );
    case "cancelled":
      return (
        <Box tone="problem" title="This order is cancelled">
          <p>{number} {cancelText(order.cancelReason)}</p>
          {order.refunds.length > 0 && <p>Your payment will be refunded in full.</p>}
          <div className="flex flex-wrap gap-3">{see}<Link href="/cart" className={mainButton}>Back to cart</Link></div>
        </Box>
      );
    case "checking":
      return gaveUp ? (
        <Box tone="waiting" title="We have not heard about your payment yet">
          <p>{number} If you have paid, this page and your order will show it as soon as we know. You do not need to pay again.</p>
          <p>If you did not pay, you can do it now.</p>
          {order.allowedActions.includes("pay") ? <PayAgain order={order}>{see}</PayAgain> : <div>{see}</div>}
        </Box>
      ) : (
        <Box tone="waiting" title="Checking your payment">
          <p className="flex items-center gap-3"><Spinner className="size-6 text-brand" /> This takes a few seconds. Please keep this page open.</p>
        </Box>
      );
  }
}

export function ResultView({ n }: { n: string }) {
  const queryClient = useQueryClient();
  const [gaveUp, setGaveUp] = useState(false);
  const { check } = useOrderActions(n);
  const { mutate: ask } = check;
  const { data: order, error } = useOrder(n, (o) => !gaveUp && (!o || resultOf(o) === "checking"));
  const confirmed = order && resultOf(order) === "confirmed";

  useEffect(() => {
    ask();
    const timer = setTimeout(() => setGaveUp(true), ASK_FOR);
    return () => clearTimeout(timer);
  }, [ask]);

  // The ordered items have left the cart.
  useEffect(() => {
    if (confirmed) queryClient.invalidateQueries({ queryKey: ["cart"] });
  }, [confirmed, queryClient]);

  if (order) return <Result order={order} gaveUp={gaveUp} />;
  if (error) {
    const unknown = error instanceof ApiFailure && error.error?.code === "NOT_FOUND";
    return <p role="alert" className="text-problem">{unknown ? `You have no order ${n}.` : "Could not load the order. Please reload the page."}</p>;
  }
  return <Loading>Loading the order…</Loading>;
}
