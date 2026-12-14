"use client";

import Link from "next/link";
import { useEffect, useId, useRef, useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { mainButton } from "@/features/ui/button";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { formatDateTime } from "@/lib/format";
import { entryProblem, onHandAfter, shortfall, signed, variantText, withOnHand, type EntryType, type Numbers } from "./stock";
import { currentOnHand, useMovements, useReservations, useStockEntry, type StockRow } from "./useStock";

const input = "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none aria-[invalid=true]:border-problem";
const pageButton = "min-h-11 rounded-[8px] px-3 text-brand hover:bg-grey disabled:text-muted";

const TYPES: { value: EntryType; label: string; quantity: string }[] = [
  { value: "RECEIVED", label: "Received", quantity: "How many arrived" },
  { value: "DAMAGED", label: "Damaged", quantity: "How many are damaged" },
  { value: "COUNTED", label: "Counted", quantity: "How many are on the shelf" },
];
const MOVEMENTS = { RECEIVED: "Received", DAMAGED: "Damaged", COUNTED: "Counted", PACKED: "Packed", RETURNED: "Back in stock" };

function EntryForm({ variantId, numbers, onNumbers }: { variantId: string; numbers: Numbers; onNumbers: (n: Numbers) => void }) {
  const id = useId();
  const save = useStockEntry(variantId);
  const [type, setType] = useState<EntryType>("RECEIVED");
  const [quantityText, setQuantityText] = useState("");
  const [note, setNote] = useState("");
  // The same key is sent again after a failure, so an entry that did arrive is not counted twice.
  const [key, setKey] = useState(() => crypto.randomUUID());
  const [message, setMessage] = useState<{ good: boolean; text: string } | null>(null);
  const quantity = quantityText === "" ? null : Number(quantityText);
  const after = onHandAfter(type, quantity, numbers.onHand);

  const submit = async () => {
    const problem = entryProblem(type, quantity, note, numbers.onHand);
    if (problem) {
      setMessage({ good: false, text: problem });
      return;
    }
    setMessage(null);
    try {
      const saved = await save.mutateAsync({
        key,
        entry: { type, quantity: quantity!, expectedOnHand: type === "COUNTED" ? numbers.onHand : null, note: note.trim() || null },
      });
      onNumbers(saved);
      setQuantityText("");
      setNote("");
      setKey(crypto.randomUUID());
      setMessage({ good: true, text: `Saved. ${saved.onHand} on hand now.` });
    } catch (e) {
      const code = e instanceof ApiFailure ? e.error?.code : undefined;
      if (code === "STOCK_CHANGED" || code === "NOT_ENOUGH_ON_HAND" || code === "KEY_REUSED") {
        const onHand = await currentOnHand(variantId).catch(() => undefined);
        if (onHand !== undefined) onNumbers(withOnHand(numbers, onHand));
        if (code === "KEY_REUSED") setKey(crypto.randomUUID());
        setMessage({ good: false, text: code === "KEY_REUSED"
          ? "Your earlier entry was already saved. Check the history below before entering more."
          : "The stock changed in the meantime. The number above is the latest; please check your entry." });
      } else if (code === "VALIDATION_FAILED") {
        setMessage({ good: false, text: (e as ApiFailure).error?.fieldErrors?.[0]?.message ?? "Please check the entry." });
      } else {
        setMessage({ good: false, text: "Could not save. Please try again; it will not be counted twice." });
      }
    }
  };

  return (
    <form noValidate className="flex flex-col gap-3 rounded-[8px] border border-line p-4" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      <fieldset>
        <legend className="mb-1 text-sm font-medium">What happened?</legend>
        <div className="grid grid-cols-3 gap-2">
          {TYPES.map((t) => (
            <label key={t.value}
              className="flex min-h-11 items-center justify-center rounded-[8px] border border-line px-2 text-sm has-checked:border-brand has-checked:bg-brand-light has-checked:font-semibold has-checked:text-brand has-focus-visible:outline-2 has-focus-visible:outline-brand">
              <input type="radio" name={`${id}-type`} className="sr-only" checked={type === t.value} onChange={() => { setType(t.value); setMessage(null); }} />
              {t.label}
            </label>
          ))}
        </div>
      </fieldset>
      <div>
        <label htmlFor={`${id}-quantity`} className="mb-1 block text-sm font-medium">{TYPES.find((t) => t.value === type)!.quantity}</label>
        <input id={`${id}-quantity`} className={input} inputMode="numeric" maxLength={7} value={quantityText} autoComplete="off"
          onChange={(e) => setQuantityText(e.target.value.replace(/\D/g, ""))} />
        {after !== null && <p className="mt-1 text-sm text-muted">On hand: {numbers.onHand} → <strong className="text-ink">{after}</strong></p>}
      </div>
      <div>
        <label htmlFor={`${id}-note`} className="mb-1 block text-sm font-medium">
          Note {type === "RECEIVED" && <span className="font-normal text-muted">(optional)</span>}
        </label>
        <input id={`${id}-note`} className={input} maxLength={200} value={note} onChange={(e) => setNote(e.target.value)} />
      </div>
      <div className="flex flex-wrap items-center gap-3">
        <button type="submit" className={mainButton} disabled={save.isPending}>
          {save.isPending && <Spinner />}
          {save.isPending ? "Saving…" : "Save entry"}
        </button>
        <p role="status" className={`flex-1 text-sm empty:hidden ${message?.good ? "text-good" : "text-problem"}`}>{message?.text}</p>
      </div>
    </form>
  );
}

function Waiting({ variantId }: { variantId: string }) {
  const { data, isPending, isError } = useReservations(variantId);
  if (isPending) return <Loading>Loading waiting orders…</Loading>;
  if (isError) return <p className="text-problem">Could not load the waiting orders.</p>;
  if (data.length === 0) return <p className="text-sm text-muted">No order is waiting for this item.</p>;
  return (
    <ul className="divide-y divide-line border-y border-line text-sm">
      {data.map((r, i) => (
        <li key={i} className="flex items-center justify-between gap-3 py-2">
          <span>
            <span className="font-medium">{r.orderNumber ?? "Order"}</span>
            <span className="block text-muted">{formatDateTime(r.at)} · {r.status === "HELD" ? "Not confirmed yet" : "To pack"}</span>
          </span>
          <span className="font-medium">{r.quantity}</span>
        </li>
      ))}
    </ul>
  );
}

function History({ variantId }: { variantId: string }) {
  const [page, setPage] = useState(1);
  const { data, isPending, isError } = useMovements(variantId, page);
  if (isPending) return <Loading>Loading the history…</Loading>;
  if (isError) return <p className="text-problem">Could not load the history.</p>;
  if (data.items.length === 0) return <p className="text-sm text-muted">Nothing yet. Enter the first items you received.</p>;
  return (
    <>
      <ul className="divide-y divide-line border-y border-line text-sm">
        {data.items.map((m, i) => (
          <li key={`${m.at}-${i}`} className="flex items-start justify-between gap-3 py-2">
            <span className="min-w-0">
              <span className="font-medium">{MOVEMENTS[m.type]}</span>
              {m.orderNumber && <span> · {m.orderNumber}</span>}
              {m.note && <span className="block break-words">{m.note}</span>}
              <span className="block text-muted">{formatDateTime(m.at)} · {m.actorName}</span>
            </span>
            <span className="shrink-0 text-right">
              <span className={`font-semibold ${m.change < 0 ? "text-problem" : m.change > 0 ? "text-good" : ""}`}>{signed(m.change)}</span>
              <span className="block text-muted">{m.onHandAfter} on hand</span>
            </span>
          </li>
        ))}
      </ul>
      {data.totalPages > 1 && (
        <nav aria-label="History pages" className="mt-2 flex items-center justify-center gap-2 text-sm">
          <button type="button" className={pageButton} disabled={page <= 1} onClick={() => setPage(page - 1)}>Newer</button>
          <span className="text-muted">Page {data.page} of {data.totalPages}</span>
          <button type="button" className={pageButton} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>Older</button>
        </nav>
      )}
    </>
  );
}

/** A side panel on a computer, the whole screen on a phone. */
export function StockPanel({ row, onClose }: { row: StockRow; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const [numbers, setNumbers] = useState<Numbers>(row);
  const missing = shortfall(numbers);
  const variant = variantText(row);

  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    return () => element?.close();
  }, []);

  return (
    <dialog ref={dialog} aria-labelledby={titleId}
      onClose={(e) => { if (!e.currentTarget.open) onClose(); }} // it can be open again when React mounts twice
      onClick={(e) => { if (e.target === e.currentTarget) e.currentTarget.close(); }}
      className="fixed inset-y-0 right-0 left-auto m-0 h-dvh max-h-none w-full max-w-lg overflow-y-auto border-l border-line bg-page text-ink backdrop:bg-black/40">
      <div className="flex min-h-full flex-col gap-6 p-4 sm:p-6">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2 id={titleId} className="text-xl font-semibold break-words">{row.productName}</h2>
            <p className="text-muted">{[variant, row.sku].filter(Boolean).join(" · ") || "One variant"}</p>
            <Link href={`/admin/products/${row.productId}`} className="text-sm text-brand hover:underline">Open the product</Link>
          </div>
          <button type="button" aria-label="Close" onClick={() => dialog.current?.close()}
            className="flex size-11 shrink-0 items-center justify-center rounded-[8px] text-2xl hover:bg-grey">×</button>
        </div>

        <dl className="grid grid-cols-3 gap-2 rounded-[8px] bg-grey p-4 text-center">
          {([["On hand", numbers.onHand], ["Reserved", numbers.reserved], ["Available", numbers.available]] as const).map(([name, n]) => (
            <div key={name} className="flex flex-col-reverse">
              <dt className="text-sm text-muted">{name}</dt>
              <dd className="text-2xl font-semibold">{n}</dd>
            </div>
          ))}
        </dl>
        {missing > 0 && (
          <p role="alert" className="rounded-[8px] bg-[#fbe9e7] px-4 py-3 text-sm text-problem">
            <strong>Shortfall: {missing}.</strong> More is promised to customers than there is on the shelf.
          </p>
        )}

        <EntryForm variantId={row.variantId} numbers={numbers} onNumbers={setNumbers} />

        <section>
          <h3 className="mb-2 font-semibold">Waiting orders</h3>
          <Waiting variantId={row.variantId} />
        </section>
        <section>
          <h3 className="mb-2 font-semibold">History</h3>
          <History variantId={row.variantId} />
        </section>
      </div>
    </dialog>
  );
}
