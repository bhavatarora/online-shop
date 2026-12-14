"use client";

import { useEffect, useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { dangerButton, mainButton, outlineButton } from "@/features/ui/button";
import { Spinner } from "@/features/ui/Spinner";
import { minutesLeft } from "./order-text";
import { useOrderActions, type Order } from "./useOrders";

function failureText(e: unknown): string {
  const code = e instanceof ApiFailure ? e.error?.code : undefined;
  if (code === "ORDER_EXPIRED") return "The time to pay for this order is over.";
  if (code === "STATUS_CHANGED") return "The order has changed in the meantime. This page now shows the latest.";
  return "That did not work. Please try again.";
}

/** Counts down on its own, so it does not stop at the time the page was opened. */
export function useMinutesLeft(expiresAt: string | null | undefined): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (!expiresAt) return;
    const timer = setInterval(() => setNow(Date.now()), 15_000);
    return () => clearInterval(timer);
  }, [expiresAt]);
  return minutesLeft(expiresAt, now);
}

export function PayAgain({ order, children }: { order: Order; children?: React.ReactNode }) {
  const { payAgain } = useOrderActions(order.orderNumber);
  const minutes = useMinutesLeft(order.expiresAt);
  return (
    <div className="flex flex-col items-start gap-2">
      <p className="text-sm text-muted">
        The items are held for you for {minutes} more {minutes === 1 ? "minute" : "minutes"}.
      </p>
      <div className="flex flex-wrap gap-3">
        <button type="button" className={mainButton} disabled={payAgain.isPending || minutes === 0} onClick={() => payAgain.mutate()}>
          {payAgain.isPending && <Spinner />}
          Pay {order.paymentStatus === "NOT_COMPLETED" ? "again" : "now"}
        </button>
        {children}
      </div>
      {payAgain.isError && <p role="alert" className="text-sm text-problem">{failureText(payAgain.error)}</p>}
    </div>
  );
}

export function OrderActions({ order }: { order: Order }) {
  const { cancel } = useOrderActions(order.orderNumber);
  const [confirming, setConfirming] = useState(false);
  const canPay = order.allowedActions.includes("pay");
  const canCancel = order.allowedActions.includes("cancel");
  if (!canPay && !canCancel && !cancel.isError) return null;

  return (
    <div className="flex flex-col gap-4 rounded-[8px] bg-grey p-4">
      {canPay && (
        <div className="flex flex-col gap-1">
          <p className="font-medium text-waiting">{order.paymentStatus === "NOT_COMPLETED" ? "The payment was not completed." : "This order is not paid yet."}</p>
          <PayAgain order={order} />
        </div>
      )}
      {canCancel && (confirming ? (
        <div role="alertdialog" aria-labelledby="cancel-q" className="rounded-[8px] border border-line bg-page p-3">
          <p id="cancel-q" className="font-medium">Cancel this order?</p>
          {order.paymentStatus === "PAID" && <p className="text-sm text-muted">The full amount will be refunded.</p>}
          <div className="mt-2 flex flex-wrap gap-2">
            <button type="button" className={`${dangerButton} border border-problem`} disabled={cancel.isPending}
              onClick={() => cancel.mutate(undefined, { onSettled: () => setConfirming(false) })}>
              {cancel.isPending && <Spinner />}
              {cancel.isPending ? "Cancelling…" : "Yes, cancel the order"}
            </button>
            <button type="button" className={outlineButton} disabled={cancel.isPending} onClick={() => setConfirming(false)}>Keep the order</button>
          </div>
        </div>
      ) : (
        <button type="button" className={`${dangerButton} self-start`} onClick={() => setConfirming(true)}>Cancel order</button>
      ))}
      {cancel.isError && <p role="alert" className="text-sm text-problem">{failureText(cancel.error)}</p>}
    </div>
  );
}
