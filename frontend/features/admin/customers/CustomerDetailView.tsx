"use client";

import Link from "next/link";
import { useState } from "react";
import { dangerButton, mainButton, outlineButton } from "@/features/ui/button";
import { useMe } from "@/features/identity/useMe";
import { ApiFailure } from "@/features/account/useAccount";
import { formatDateTime, formatPhone } from "@/lib/format";
import { CustomerStatus, sourceText } from "./CustomerStatus";
import { useBlock, useCustomer } from "./useCustomers";
import { Loading, Spinner } from "@/features/ui/Spinner";

const ACTIONS: Record<string, string> = {
  BLOCKED: "Blocked",
  UNBLOCKED: "Unblocked",
  ROLE_CHANGED: "Role changed",
  DELETED: "Account deleted",
};

export function CustomerDetailView({ accountId }: { accountId: string }) {
  const { data: c, isPending, isError, error } = useCustomer(accountId);
  const { data: me } = useMe();
  const block = useBlock(accountId);
  const [reason, setReason] = useState("");
  const [open, setOpen] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  if (isPending) return <Loading>Loading the customer…</Loading>;
  if (isError || !c) {
    const notFound = error instanceof ApiFailure && error.error?.code === "NOT_FOUND";
    return <p className="text-problem">{notFound ? "This customer does not exist." : "Could not load the customer."}</p>;
  }

  const isMe = me?.loggedIn && me.email === c.email;
  const canBlock = c.userStatus === "ACTIVE" && !isMe;
  const canUnblock = c.userStatus === "BLOCKED";
  const doBlock = canBlock;

  return (
    <div className="flex max-w-3xl flex-col gap-6">
      <p className="text-sm">
        <Link href="/admin/customers" className="text-brand hover:underline">
          Customers
        </Link>
      </p>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <h1 className="text-[28px] font-semibold">{c.name || "(no name)"}</h1>
        <CustomerStatus status={c.userStatus} />
      </div>

      <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 rounded-[8px] bg-grey p-4 text-sm">
        <dt className="text-muted">Email</dt>
        <dd>{c.email ?? "—"}</dd>
        <dt className="text-muted">Phone</dt>
        <dd>{c.phone ? formatPhone(c.phone) : "—"}</dd>
        <dt className="text-muted">Source</dt>
        <dd>{sourceText(c.source)}</dd>
        <dt className="text-muted">Customer since</dt>
        <dd>{formatDateTime(c.createdAt)}</dd>
        <dt className="text-muted">Orders</dt>
        <dd>{c.orderCount === 0 ? "No orders yet" : c.orderCount}</dd>
      </dl>

      {(canBlock || canUnblock) && (
        <section aria-labelledby="block" className="flex flex-col gap-3">
          <h2 id="block" className="text-xl font-semibold">
            {doBlock ? "Block this customer" : "Unblock this customer"}
          </h2>
          {!open ? (
            <button type="button" className={`${doBlock ? dangerButton : outlineButton} self-start ${doBlock ? "border border-problem" : ""}`}
              onClick={() => { setOpen(true); setProblem(null); }}>
              {doBlock ? "Block…" : "Unblock…"}
            </button>
          ) : (
            <form
              className="flex flex-col gap-3 rounded-[8px] border border-line p-4"
              onSubmit={async (e) => {
                e.preventDefault();
                if (!reason.trim()) {
                  setProblem("Enter a reason.");
                  return;
                }
                try {
                  await block.mutateAsync({ block: doBlock, reason });
                  setOpen(false);
                  setReason("");
                } catch (err) {
                  const code = err instanceof ApiFailure ? err.error?.code : undefined;
                  setProblem(code === "STATUS_CHANGED" ? "Someone else changed this customer. The page now shows the latest." : "Could not save. Please try again.");
                }
              }}
            >
              <label htmlFor="reason" className="text-sm font-medium">
                Reason <span className="font-normal text-muted">(kept in the history)</span>
              </label>
              <input id="reason" maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)}
                className="min-h-11 rounded-[8px] border border-line px-3 focus:border-brand focus:outline-none" />
              {doBlock && (
                <p className="text-sm text-muted">The customer is logged out on all devices at once and cannot log in until unblocked.</p>
              )}
              {problem && <p role="alert" className="text-sm text-problem">{problem}</p>}
              <div className="flex gap-3">
                <button type="submit" className={mainButton} disabled={block.isPending}>
                  {block.isPending && <Spinner />}
                  {doBlock ? "Block customer" : "Unblock customer"}
                </button>
                <button type="button" className={outlineButton} disabled={block.isPending} onClick={() => setOpen(false)}>
                  Cancel
                </button>
              </div>
            </form>
          )}
        </section>
      )}
      {isMe && <p className="text-sm text-muted">This is your own account; you cannot block yourself.</p>}

      <section aria-labelledby="history">
        <h2 id="history" className="mb-3 text-xl font-semibold">
          History
        </h2>
        {c.userHistory.length === 0 ? (
          <p className="text-muted">Nothing yet.</p>
        ) : (
          <ol className="flex flex-col gap-3 border-l-2 border-brand-light pl-4">
            {c.userHistory.map((h, i) => (
              <li key={i}>
                <p className="font-medium">{ACTIONS[h.action] ?? h.action}</p>
                <p className="text-sm text-muted">
                  {formatDateTime(h.at)} · by {h.actorName}
                </p>
                {h.reason && <p className="text-sm">{h.reason}</p>}
              </li>
            ))}
          </ol>
        )}
      </section>
    </div>
  );
}
