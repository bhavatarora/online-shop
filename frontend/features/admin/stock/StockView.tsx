"use client";

import { useId, useState } from "react";
import { SearchIcon } from "@/features/ui/icons";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { shortfall, variantText } from "./stock";
import { StockPanel } from "./StockPanel";
import { useStock, type StockFilter, type StockRow } from "./useStock";

const FILTERS: { value: StockFilter; label: string; none: string }[] = [
  { value: "ALL", label: "All", none: "No products yet. Create a product first; then enter its stock here." },
  { value: "OUT_OF_STOCK", label: "Out of stock", none: "Nothing is out of stock." },
  { value: "SHORTFALL", label: "Shortfall", none: "No shortfall: everything promised to customers is on the shelf." },
];
const pageButton = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3 text-brand hover:bg-grey disabled:text-muted";

function State({ row }: { row: StockRow }) {
  if (shortfall(row) > 0) return <span className="font-medium text-problem">Shortfall {shortfall(row)}</span>;
  if (row.available === 0) return <span className="font-medium text-waiting">Out of stock</span>;
  return <span className="text-good">In stock</span>;
}

export function StockView() {
  const searchId = useId();
  const [typed, setTyped] = useState("");
  const [q, setQ] = useState("");
  const [filter, setFilter] = useState<StockFilter>("ALL");
  const [page, setPage] = useState(1);
  const [selected, setSelected] = useState<StockRow | null>(null);
  const { data, isPending, isError, isFetching } = useStock(q, filter, page);

  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-[28px] font-semibold">Stock</h1>
      <div className="flex flex-wrap items-center gap-3">
        <form role="search" className="flex w-full sm:w-96"
          onSubmit={(e) => { e.preventDefault(); setQ(typed.trim()); setPage(1); }}>
          <label htmlFor={searchId} className="sr-only">Search by name, keyword or SKU</label>
          <input id={searchId} type="search" value={typed} onChange={(e) => setTyped(e.target.value)} placeholder="Name, keyword or SKU"
            className="min-h-11 w-full min-w-0 rounded-l-[8px] border border-r-0 border-line px-3 focus:border-brand focus:outline-none" />
          <button type="submit" aria-label="Search"
            className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
            {isFetching ? <Spinner /> : <SearchIcon className="size-5" />}
          </button>
        </form>
        <div role="group" aria-label="Filter" className="flex flex-wrap gap-2">
          {FILTERS.map((f) => (
            <button key={f.value} type="button" aria-pressed={filter === f.value} onClick={() => { setFilter(f.value); setPage(1); }}
              className="min-h-11 rounded-[8px] border border-line px-3 text-sm hover:border-brand aria-pressed:border-brand aria-pressed:bg-brand-light aria-pressed:font-semibold aria-pressed:text-brand">
              {f.label}
            </button>
          ))}
        </div>
      </div>

      {isPending && <Loading>Loading stock…</Loading>}
      {isError && <p className="text-problem">Could not load the stock. Please reload.</p>}
      {data && data.items.length === 0 && (
        <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">
          {q ? `Nothing matches “${q}”.` : FILTERS.find((f) => f.value === filter)!.none}
        </p>
      )}
      {data && data.items.length > 0 && (
        <div className={isFetching ? "opacity-60" : ""}>
          <p className="mb-2 text-sm text-muted">{data.totalItems} {data.totalItems === 1 ? "item" : "items"}</p>
          <table className="hidden w-full border-collapse text-sm md:table">
            <thead>
              <tr className="border-b border-line text-left text-muted">
                <th className="py-2 pr-3 font-medium">Product</th>
                <th className="py-2 pr-3 font-medium">Size, colour</th>
                <th className="py-2 pr-3 font-medium">SKU</th>
                <th className="py-2 pr-3 text-right font-medium">On hand</th>
                <th className="py-2 pr-3 text-right font-medium">Reserved</th>
                <th className="py-2 pr-3 text-right font-medium">Available</th>
                <th className="py-2 pr-3 text-right font-medium">Waiting customers</th>
                <th className="py-2 font-medium">Status</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((r) => (
                <tr key={r.variantId} className="cursor-pointer border-b border-line hover:bg-grey" onClick={() => setSelected(r)}>
                  <td className="pr-3">
                    <button type="button" className="min-h-11 text-left font-medium text-brand hover:underline">{r.productName}</button>
                  </td>
                  <td className="pr-3">{variantText(r) || "—"}</td>
                  <td className="pr-3">{r.sku ?? "—"}</td>
                  <td className="pr-3 text-right">{r.onHand}</td>
                  <td className="pr-3 text-right">{r.reserved}</td>
                  <td className="pr-3 text-right font-semibold">{r.available}</td>
                  <td className="pr-3 text-right">{r.waitingCustomers || "—"}</td>
                  <td><State row={r} /></td>
                </tr>
              ))}
            </tbody>
          </table>
          <ul className="flex flex-col gap-3 md:hidden">
            {data.items.map((r) => (
              <li key={r.variantId}>
                <button type="button" onClick={() => setSelected(r)} className="block w-full rounded-[8px] border border-line p-3 text-left hover:border-brand">
                  <span className="flex items-start justify-between gap-2">
                    <span className="min-w-0 font-semibold break-words">{r.productName}</span>
                    <span className="shrink-0 text-sm"><State row={r} /></span>
                  </span>
                  <span className="block text-sm text-muted">{[variantText(r), r.sku].filter(Boolean).join(" · ") || "One variant"}</span>
                  <span className="mt-1 block text-sm">
                    <strong>{r.available}</strong> available · {r.onHand} on hand · {r.reserved} reserved
                    {r.waitingCustomers > 0 && ` · ${r.waitingCustomers} waiting`}
                  </span>
                </button>
              </li>
            ))}
          </ul>
          {data.totalPages > 1 && (
            <nav aria-label="Pages" className="mt-6 flex items-center justify-center gap-2">
              <button type="button" className={pageButton} disabled={page <= 1} onClick={() => setPage(page - 1)}>Previous</button>
              <span className="text-sm text-muted">Page {data.page} of {data.totalPages}</span>
              <button type="button" className={pageButton} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
            </nav>
          )}
        </div>
      )}

      {selected && <StockPanel key={selected.variantId} row={selected} onClose={() => setSelected(null)} />}
    </div>
  );
}
