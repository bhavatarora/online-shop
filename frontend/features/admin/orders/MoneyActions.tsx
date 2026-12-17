"use client";

import { useState } from "react";
import { dangerButton, mainButton, outlineButton } from "@/features/ui/button";
import { Spinner } from "@/features/ui/Spinner";
import { paiseFromRupees, rupeesValue } from "./admin-order-text";
import { problemText } from "./OrderSteps";
import { useOrderStep, type AdminOrder, type StepRequest } from "./useAdminOrders";

type Payment = AdminOrder["payments"][number];
type Refund = AdminOrder["refunds"][number];
type Return = AdminOrder["returns"][number];

const input = "min-h-11 w-full rounded-[8px] border border-line px-3 focus:border-brand focus:outline-none";

/**
 * A button, or a button that opens one field first. The field is sent as `toRequest(value)`; a null request means the
 * value is not right, and `invalid` says why.
 */
function Action({ order, label, danger, field, toRequest, invalid, hint }: {
  order: AdminOrder;
  label: string;
  danger?: boolean;
  field?: { label: string; initial?: string; inputMode?: "decimal" | "text"; max?: number };
  toRequest: (value: string) => StepRequest | null;
  invalid?: string;
  hint?: string;
}) {
  const step = useOrderStep(order.orderNumber);
  const [open, setOpen] = useState(false);
  const [value, setValue] = useState(field?.initial ?? "");
  const [problem, setProblem] = useState<string | null>(null);
  const buttonClass = danger ? `${dangerButton} border border-problem` : outlineButton;

  async function send() {
    const request = toRequest(value);
    if (!request) {
      setProblem(invalid ?? "Please check what you entered.");
      return;
    }
    setProblem(null);
    try {
      await step.mutateAsync(request);
      setOpen(false);
    } catch (error) {
      setProblem(problemText(error));
    }
  }

  if (!field) {
    return (
      <span className="flex flex-col gap-1">
        <button type="button" className={buttonClass} disabled={step.isPending} onClick={send}>
          {step.isPending && <Spinner />}
          {label}
        </button>
        {problem && <span role="alert" className="text-sm text-problem">{problem}</span>}
      </span>
    );
  }
  if (!open) {
    return (
      <button type="button" className={buttonClass} onClick={() => { setOpen(true); setProblem(null); }}>
        {label}…
      </button>
    );
  }
  return (
    <form className="flex w-full flex-col gap-2 rounded-[8px] border border-line p-3"
      onSubmit={(e) => { e.preventDefault(); void send(); }}>
      <label className="flex flex-col gap-1 text-sm font-medium">
        {field.label}
        {hint && <span className="font-normal text-muted">{hint}</span>}
        <input required autoFocus inputMode={field.inputMode ?? "text"} maxLength={field.max ?? 100} value={value}
          onChange={(e) => setValue(e.target.value)} className={input} />
      </label>
      {problem && <p role="alert" className="text-sm text-problem">{problem}</p>}
      <div className="flex flex-wrap gap-2">
        <button type="submit" className={danger ? `${dangerButton} border border-problem` : mainButton} disabled={step.isPending}>
          {step.isPending && <Spinner />}
          {label}
        </button>
        <button type="button" className={outlineButton} disabled={step.isPending} onClick={() => setOpen(false)}>
          Close
        </button>
      </div>
    </form>
  );
}

export function PaymentActions({ order, payment }: { order: AdminOrder; payment: Payment }) {
  if (!payment.allowedActions.includes("received")) return null;
  return (
    <div className="mt-2 flex flex-wrap gap-2">
      <Action order={order} label="Courier paid the cash" field={{ label: "Reference of the courier's payment" }}
        hint="Such as the remittance or transfer number."
        toRequest={(reference) => ({ step: "payment-received", id: payment.id, body: { reference } })} />
    </div>
  );
}

export function RefundActions({ order, refund }: { order: AdminOrder; refund: Refund }) {
  if (refund.allowedActions.length === 0) return null;
  return (
    <div className="mt-2 flex flex-wrap gap-2">
      {refund.allowedActions.includes("retry") && (
        <Action order={order} label="Try again through the payment provider"
          toRequest={() => ({ step: "refund-retry", id: refund.id })} />
      )}
      {refund.allowedActions.includes("sent") && (
        <Action order={order} label="Mark as transferred" field={{ label: "Reference of your bank transfer" }}
          hint={refund.status === "FAILED"
            ? "Only after the payment provider confirmed that it did not send this refund. You may be asked to log in again."
            : "After you sent the money to the customer. You may be asked to log in again."}
          toRequest={(transferReference) => ({ step: "refund-sent", id: refund.id, body: { transferReference } })} />
      )}
    </div>
  );
}

export function ReturnActions({ order, ret }: { order: AdminOrder; ret: Return }) {
  if (ret.allowedActions.length === 0) return null;
  return (
    <div className="mt-2 flex flex-wrap gap-2">
      {ret.allowedActions.includes("approve") && (
        <Action order={order} label="Approve" toRequest={() => ({ step: "return-approve", id: ret.id })} />
      )}
      {ret.allowedActions.includes("receive") && (
        <Action order={order} label="Items received" toRequest={() => ({ step: "return-receive", id: ret.id })} />
      )}
      {ret.allowedActions.includes("accept") && (
        <Action order={order} label="Accept and refund"
          field={{ label: "Refund in rupees", initial: rupeesValue(ret.suggestedRefundPaise), inputMode: "decimal", max: 12 }}
          hint="Suggested: the item prices minus their share of any discount, plus delivery when everything comes back. You may be asked to log in again."
          invalid="Enter the amount in rupees, such as 849 or 849.50."
          toRequest={(value) => {
            const refundPaise = paiseFromRupees(value);
            return refundPaise === null ? null : { step: "return-accept", id: ret.id, body: { refundPaise } };
          }} />
      )}
      {ret.allowedActions.includes("reject") && (
        <Action order={order} label="Reject" danger field={{ label: "Why it is rejected", max: 300 }}
          hint="The customer may be told this reason."
          toRequest={(reason) => ({ step: "return-reject", id: ret.id, body: { reason } })} />
      )}
    </div>
  );
}
