"use client";

import { useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { dangerButton, mainButton, outlineButton } from "@/features/ui/button";
import { Spinner } from "@/features/ui/Spinner";
import {
  corrections, indiaDateTimeValue, indiaDay, instantFromIndia, leftToReturn, paiseFromRupees, reportedRange, returnReasonText,
  rupeesValue,
} from "./admin-order-text";
import { useOrderStep, type AdminAction, type AdminOrder, type StepRequest } from "./useAdminOrders";

const input = "min-h-11 w-full rounded-[8px] border border-line px-3 focus:border-brand focus:outline-none";
const panel = "flex flex-col gap-3 rounded-[8px] border border-line p-4";

/** The steps that move an order forward; the first allowed one is the main button. */
const FORWARD: AdminAction[] = ["confirm", "pack", "book", "ship", "deliver"];

const LABELS: Record<AdminAction, string> = {
  confirm: "Confirm order",
  pack: "Mark as packed",
  book: "Book parcel",
  ship: "Picked up by the courier",
  attemptFailed: "Delivery attempt failed",
  deliver: "Mark as delivered",
  notDelivered: "Not delivered",
  restock: "Put good items back in stock",
  resend: "Send the same parcel again",
  resendReplacement: "Pack a replacement",
  refund: "Refund",
  correct: "Correct a mistake",
  returnItems: "Record a return",
  cancel: "Cancel order",
};

/** What went wrong, in words for the admin. */
export function problemText(error: unknown): string {
  const e = error instanceof ApiFailure ? error.error : undefined;
  switch (e?.code) {
    case "STATUS_CHANGED":
      return "Someone else changed this order. The page now shows the latest; what you typed is kept.";
    case "VALIDATION_FAILED":
      return e.fieldErrors?.map((f) => f.message).join(". ") || "Please check what you entered.";
    case "INSUFFICIENT_STOCK":
      return "There is not enough stock for a replacement. Add stock first.";
    case "NOT_ENOUGH_ON_HAND":
      return "The shelf has fewer items than the order. Check the stock first.";
    case "RECENT_LOGIN_REQUIRED":
      return "For money, please log in again. You are on your way to the login; then try once more.";
    case "REFUND_TOO_HIGH":
      return "That is more than is left of the payment.";
    case "RETURN_NOT_ALLOWED":
      return "This return is outside the order's return policy: check the reason and the day it was reported.";
    case "KEY_REUSED":
      return "This form was already sent with other details. Close it and start again.";
    default:
      return "Could not save. Please try again.";
  }
}

export function OrderSteps({ order }: { order: AdminOrder }) {
  const step = useOrderStep(order.orderNumber);
  const [open, setOpen] = useState<AdminAction | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const main = order.allowedActions.find((a) => FORWARD.includes(a));

  async function run(request: StepRequest) {
    setProblem(null);
    try {
      await step.mutateAsync(request);
      setOpen(null);
    } catch (error) {
      setProblem(problemText(error));
    }
  }

  const buttonClass = (a: AdminAction) => (a === "cancel" ? `${dangerButton} border border-problem` : a === main ? mainButton : outlineButton);

  if (order.allowedActions.length === 0) {
    return <p className="text-sm text-muted">Nothing more to do with this order.</p>;
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap gap-2">
        {order.allowedActions.map((a) => (
          <button key={a} type="button" className={buttonClass(a)} aria-expanded={open === a} disabled={step.isPending}
            onClick={() => {
              setProblem(null);
              if (a === "confirm" || a === "pack") {
                setOpen(null);
                void run({ step: a });
              } else {
                setOpen(open === a ? null : a);
              }
            }}>
            {step.isPending && step.variables?.step === a && <Spinner />}
            {LABELS[a]}
            {a !== "confirm" && a !== "pack" && "…"}
          </button>
        ))}
      </div>
      {problem && !open && <p role="alert" className="text-sm text-problem">{problem}</p>}
      {open && (
        <StepForm key={open} action={open} order={order} saving={step.isPending} problem={problem}
          onSend={run} onClose={() => { setOpen(null); setProblem(null); }} />
      )}
    </div>
  );
}

function StepForm({ action, order, saving, problem, onSend, onClose }: {
  action: AdminAction;
  order: AdminOrder;
  saving: boolean;
  problem: string | null;
  onSend: (request: StepRequest) => void;
  onClose: () => void;
}) {
  const booked = order.shipments[0]?.status === "BOOKED" ? order.shipments[0] : undefined;
  const pickedUp = order.shipments[0]?.pickedUpAt;
  const today = indiaDay(new Date());
  const options = corrections(order.status);

  const [note, setNote] = useState("");
  const [courierName, setCourierName] = useState(booked?.courierName ?? "");
  const [trackingNumber, setTrackingNumber] = useState(booked?.trackingNumber ?? "");
  const [trackingUrl, setTrackingUrl] = useState(booked?.trackingUrl ?? "");
  const [pickedUpAt, setPickedUpAt] = useState(indiaDateTimeValue(new Date()));
  const [deliveredOn, setDeliveredOn] = useState(today);
  const [outcome, setOutcome] = useState<"RETURNED" | "LOST">("RETURNED");
  const [good, setGood] = useState<Record<string, number>>(
    Object.fromEntries(order.items.map((i) => [i.variantId, i.quantity])),
  );
  const [correction, setCorrection] = useState(0);
  const [newDate, setNewDate] = useState(order.deliveredOn ?? today);
  const [amount, setAmount] = useState(order.suggestedRefundPaise ? rupeesValue(order.suggestedRefundPaise) : "");
  const [returnKey] = useState(() => crypto.randomUUID());
  const left = leftToReturn(order);
  const range = order.deliveredOn ? reportedRange(order.deliveredOn, order.returnPolicy.days, today) : { min: today, max: today };
  const [returned, setReturned] = useState<Record<string, number>>({});
  const [reason, setReason] = useState(order.returnPolicy.reasons[0] ?? "DEFECTIVE");
  const [reportedOn, setReportedOn] = useState(range.max);
  const [localProblem, setLocalProblem] = useState<string | null>(null);

  const minDate = pickedUp ? indiaDay(new Date(pickedUp)) : undefined;
  const chosen = options[correction];

  function submit() {
    switch (action) {
      case "book":
        return onSend({ step: "book", body: { courierName, trackingNumber, trackingUrl: trackingUrl || null } });
      case "ship":
        return onSend({ step: "ship", body: { pickedUpAt: instantFromIndia(pickedUpAt) } });
      case "attemptFailed":
        return onSend({ step: "attempt-failed", body: { note } });
      case "deliver":
        return onSend({ step: "deliver", body: { deliveredOn } });
      case "notDelivered":
        return onSend({ step: "not-delivered", body: { outcome, note } });
      case "restock":
        return onSend({ step: "restock", body: order.items.map((i) => ({ variantId: i.variantId, quantity: good[i.variantId] ?? 0 })) });
      case "resend":
        return onSend({ step: "resend", body: { replacement: false } });
      case "resendReplacement":
        return onSend({ step: "resend", body: { replacement: true } });
      case "correct":
        return onSend({
          step: "correct",
          body: { toStatus: chosen.toStatus, deliveredOn: chosen.needsDate ? newDate : null, reason: note },
        });
      case "cancel":
        return onSend({ step: "cancel", body: { note } });
      case "refund": {
        const paise = paiseFromRupees(amount);
        if (paise === null) return setLocalProblem("Enter the amount in rupees, such as 849 or 849.50.");
        return onSend({ step: "refund", body: { amountPaise: paise } });
      }
      case "returnItems": {
        const items = order.items.filter((i) => (returned[i.id] ?? 0) > 0).map((i) => ({ orderItemId: i.id, quantity: returned[i.id] }));
        if (items.length === 0) return setLocalProblem("Enter how many of at least one item come back.");
        return onSend({ step: "return", key: returnKey, body: { reason, description: note.trim() || null, reportedOn, items } });
      }
    }
  }

  const noteField = (label: string, hint?: string, max = 300) => (
    <label className="flex flex-col gap-1 text-sm font-medium">
      {label}
      {hint && <span className="font-normal text-muted">{hint}</span>}
      <textarea required maxLength={max} rows={2} value={note} onChange={(e) => setNote(e.target.value)} className={`${input} py-2`} />
    </label>
  );

  return (
    <form className={panel} onSubmit={(e) => { e.preventDefault(); setLocalProblem(null); submit(); }}>
      <h3 className="font-semibold">{LABELS[action]}</h3>

      {action === "book" && (
        <>
          <label className="flex flex-col gap-1 text-sm font-medium">
            Courier
            <input required maxLength={80} value={courierName} onChange={(e) => setCourierName(e.target.value)} className={input} />
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium">
            Tracking number
            <input required maxLength={80} value={trackingNumber} onChange={(e) => setTrackingNumber(e.target.value)} className={input} />
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium">
            Tracking link <span className="font-normal text-muted">(optional; the customer sees it)</span>
            <input type="url" maxLength={500} placeholder="https://" value={trackingUrl} onChange={(e) => setTrackingUrl(e.target.value)} className={input} />
          </label>
        </>
      )}

      {action === "ship" && (
        <label className="flex flex-col gap-1 text-sm font-medium">
          Picked up at
          <input type="datetime-local" required max={indiaDateTimeValue(new Date())} value={pickedUpAt}
            onChange={(e) => setPickedUpAt(e.target.value)} className={input} />
        </label>
      )}

      {action === "attemptFailed" && noteField("What happened", "Kept in the history; the parcel stays with the courier.")}

      {action === "deliver" && (
        <>
          <label className="flex flex-col gap-1 text-sm font-medium">
            Delivered on
            <input type="date" required min={minDate} max={today} value={deliveredOn}
              onChange={(e) => setDeliveredOn(e.target.value)} className={input} />
          </label>
          {order.paymentMethod === "COD" && <p className="text-sm text-muted">The cash counts as collected by the courier.</p>}
        </>
      )}

      {action === "notDelivered" && (
        <>
          <fieldset className="flex flex-col gap-2 text-sm">
            <legend className="mb-1 font-medium">What happened to the parcel</legend>
            <label className="flex min-h-11 items-center gap-2">
              <input type="radio" name="outcome" checked={outcome === "RETURNED"} onChange={() => setOutcome("RETURNED")} />
              It came back to the shop
            </label>
            <label className="flex min-h-11 items-center gap-2">
              <input type="radio" name="outcome" checked={outcome === "LOST"} onChange={() => setOutcome("LOST")} />
              It was lost
            </label>
          </fieldset>
          {noteField("Note")}
        </>
      )}

      {action === "restock" && (
        <>
          <p className="text-sm text-muted">
            How many of each item can be sold again? This can be done only once; enter 0 for damaged items.
          </p>
          {order.items.map((i) => (
            <label key={i.variantId} className="flex items-center justify-between gap-3 text-sm">
              <span>
                {i.name}
                {(i.size || i.colour) && <span className="text-muted"> · {[i.size, i.colour].filter(Boolean).join(", ")}</span>}
                <span className="text-muted"> (of {i.quantity})</span>
              </span>
              <input type="number" min={0} max={i.quantity} required value={good[i.variantId] ?? 0}
                onChange={(e) => setGood({ ...good, [i.variantId]: Number(e.target.value) })}
                className="min-h-11 w-20 rounded-[8px] border border-line px-2 text-right focus:border-brand focus:outline-none" />
            </label>
          ))}
        </>
      )}

      {action === "resend" && (
        <p className="text-sm text-muted">The parcel that came back is sent as it is; stock does not change. Book it again next.</p>
      )}

      {action === "resendReplacement" && (
        <p className="text-sm text-muted">
          New items are taken from stock and packed. Put good items from a returned parcel back in stock first. Book the new parcel next.
        </p>
      )}

      {action === "correct" && (
        <>
          <fieldset className="flex flex-col gap-2 text-sm">
            <legend className="mb-1 font-medium">What was wrong</legend>
            {options.map((o, i) => (
              <label key={o.label} className="flex min-h-11 items-center gap-2">
                <input type="radio" name="correction" checked={correction === i} onChange={() => setCorrection(i)} />
                {o.label}
              </label>
            ))}
          </fieldset>
          {chosen?.needsDate && (
            <label className="flex flex-col gap-1 text-sm font-medium">
              Delivered on
              <input type="date" required min={minDate} max={today} value={newDate}
                onChange={(e) => setNewDate(e.target.value)} className={input} />
            </label>
          )}
          {noteField("Reason", "Kept in the history.")}
        </>
      )}

      {action === "refund" && (
        <>
          <label className="flex flex-col gap-1 text-sm font-medium">
            Amount in rupees
            <span className="font-normal text-muted">Suggested: the total without the delivery charge. It is refunded to the way the customer paid.</span>
            <input inputMode="decimal" required value={amount} onChange={(e) => setAmount(e.target.value)} className={input} />
          </label>
          <p className="text-sm text-muted">You may be asked to log in again, because this sends money.</p>
        </>
      )}

      {action === "returnItems" && (
        <>
          <p className="text-sm text-muted">
            Under the order&apos;s policy: {order.returnPolicy.days} days from delivery. Returned items do not go back to stock.
          </p>
          {order.items.map((i) => (
            <label key={i.id} className="flex items-center justify-between gap-3 text-sm">
              <span>
                {i.name}
                {(i.size || i.colour) && <span className="text-muted"> · {[i.size, i.colour].filter(Boolean).join(", ")}</span>}
                <span className="text-muted"> ({left[i.id] ?? 0} can be returned)</span>
              </span>
              <input type="number" min={0} max={left[i.id] ?? 0} value={returned[i.id] ?? 0} disabled={(left[i.id] ?? 0) === 0}
                onChange={(e) => setReturned({ ...returned, [i.id]: Number(e.target.value) })}
                className="min-h-11 w-20 rounded-[8px] border border-line px-2 text-right focus:border-brand focus:outline-none" />
            </label>
          ))}
          <label className="flex flex-col gap-1 text-sm font-medium">
            Reason
            <select value={reason} onChange={(e) => setReason(e.target.value as typeof reason)} className={input}>
              {order.returnPolicy.reasons.map((r) => (
                <option key={r} value={r}>{returnReasonText(r)}</option>
              ))}
            </select>
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium">
            Reported by the customer on
            <input type="date" required min={range.min} max={range.max} value={reportedOn}
              onChange={(e) => setReportedOn(e.target.value)} className={input} />
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium">
            What is wrong <span className="font-normal text-muted">(optional)</span>
            <textarea maxLength={500} rows={2} value={note} onChange={(e) => setNote(e.target.value)} className={`${input} py-2`} />
          </label>
        </>
      )}

      {action === "cancel" && (
        <>
          {noteField("Note", "Why the order is cancelled; kept in the history.", 500)}
          <p className="text-sm text-muted">
            {order.status === "PACKED" ? "The packed items go back to stock and a booked parcel is cancelled. " : "The items are released. "}
            {order.payments.some((p) => p.counts && p.status === "PAID") ? "What was paid is refunded." : "Nothing was paid, so nothing is refunded."}
          </p>
        </>
      )}

      {(localProblem ?? problem) && <p role="alert" className="text-sm text-problem">{localProblem ?? problem}</p>}
      <div className="flex flex-wrap gap-3">
        <button type="submit" disabled={saving}
          className={action === "cancel" ? `${dangerButton} border border-problem` : mainButton}>
          {saving && <Spinner />}
          {action === "cancel" ? "Cancel order" : "Save"}
        </button>
        <button type="button" className={outlineButton} disabled={saving} onClick={onClose}>
          Close
        </button>
      </div>
    </form>
  );
}

export function NoteForm({ order }: { order: AdminOrder }) {
  const step = useOrderStep(order.orderNumber);
  const [note, setNote] = useState("");
  const [problem, setProblem] = useState<string | null>(null);
  return (
    <form className="flex flex-col gap-2"
      onSubmit={async (e) => {
        e.preventDefault();
        setProblem(null);
        try {
          await step.mutateAsync({ step: "notes", body: { note } });
          setNote("");
        } catch (error) {
          setProblem(problemText(error));
        }
      }}>
      <label htmlFor="order-note" className="text-sm font-medium">
        Add a note <span className="font-normal text-muted">(only admins see it)</span>
      </label>
      <textarea id="order-note" required maxLength={500} rows={2} value={note} onChange={(e) => setNote(e.target.value)}
        className={`${input} py-2`} />
      {problem && <p role="alert" className="text-sm text-problem">{problem}</p>}
      <button type="submit" className={`${outlineButton} self-start`} disabled={step.isPending}>
        {step.isPending && <Spinner />}
        Add note
      </button>
    </form>
  );
}
