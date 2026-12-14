"use client";

import { useEffect, useState } from "react";
import { dangerButton, mainButton, outlineButton } from "@/features/ui/button";

/** Pay again (with time left) and Cancel with confirmation, as allowed by the order. */
export function OrderActions({ actions, expiresAt }: { actions: ("cancel" | "pay")[]; expiresAt?: string }) {
  const [confirming, setConfirming] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [minutesLeft, setMinutesLeft] = useState<number | null>(null);
  useEffect(() => {
    if (!expiresAt) return;
    const update = () => setMinutesLeft(Math.max(0, Math.round((new Date(expiresAt).getTime() - Date.now()) / 60000)));
    update();
    const timer = setInterval(update, 30_000);
    return () => clearInterval(timer);
  }, [expiresAt]);
  if (actions.length === 0) return null;

  return (
    <div className="flex flex-col gap-3 rounded-[8px] bg-grey p-4">
      {actions.includes("pay") && (
        <div>
          <p className="font-medium text-waiting">Payment not completed.</p>
          <p className="text-sm text-muted">
            The items are held for you {minutesLeft && minutesLeft > 0 ? `for ${minutesLeft} more minutes` : "for a short time"}.
          </p>
          <button type="button" className={`${mainButton} mt-2`} onClick={() => setMessage("Prototype: the payment page opens here from session 12.")}>
            Pay again
          </button>
        </div>
      )}
      {actions.includes("cancel") &&
        (confirming ? (
          <div role="alertdialog" aria-labelledby="cancel-q" className="rounded-[8px] border border-line bg-page p-3">
            <p id="cancel-q" className="font-medium">
              Cancel this order?
            </p>
            <p className="text-sm text-muted">If you have paid, the full amount will be refunded.</p>
            <div className="mt-2 flex flex-wrap gap-2">
              <button type="button" className={`${dangerButton} border border-problem`} onClick={() => { setConfirming(false); setMessage("Prototype: the order would now be cancelled."); }}>
                Yes, cancel the order
              </button>
              <button type="button" className={outlineButton} onClick={() => setConfirming(false)}>
                Keep the order
              </button>
            </div>
          </div>
        ) : (
          <button type="button" className={`${dangerButton} self-start`} onClick={() => setConfirming(true)}>
            Cancel order
          </button>
        ))}
      <p role="status" className="text-sm text-good empty:hidden">
        {message}
      </p>
    </div>
  );
}
