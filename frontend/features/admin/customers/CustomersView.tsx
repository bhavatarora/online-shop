"use client";

import Link from "next/link";
import { useState } from "react";
import { SearchIcon } from "@/features/ui/icons";
import { clickableRow, rowLink } from "@/features/ui/button";
import { formatPhone } from "@/lib/format";
import { CustomerStatus, sourceText } from "./CustomerStatus";
import { useCustomers } from "./useCustomers";
import { Loading, Spinner } from "@/features/ui/Spinner";

const cell = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3";

export function CustomersView() {
  const [typed, setTyped] = useState("");
  const [q, setQ] = useState("");
  const [page, setPage] = useState(1);
  const { data, isPending, isError, isFetching } = useCustomers(q, page);

  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-[28px] font-semibold">Customers</h1>
      <form
        role="search"
        className="flex w-full sm:w-96"
        onSubmit={(e) => {
          e.preventDefault();
          setQ(typed.trim());
          setPage(1);
        }}
      >
        <label htmlFor="customer-search" className="sr-only">
          Search by name, phone or email
        </label>
        <input id="customer-search" type="search" value={typed} onChange={(e) => setTyped(e.target.value)}
          placeholder="Name, phone or email"
          className="min-h-11 w-full min-w-0 rounded-l-[8px] border border-r-0 border-line px-3 focus:border-brand focus:outline-none" />
        <button type="submit" aria-label="Search"
          className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
          {isFetching ? <Spinner /> : <SearchIcon className="size-5" />}
        </button>
      </form>

      {isPending && <Loading>Loading customers…</Loading>}
      {isError && <p className="text-problem">Could not load the customers. Please reload.</p>}
      {data && data.items.length === 0 && (
        <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">
          {q ? `No customers match “${q}”.` : "No customers yet."}
        </p>
      )}
      {data && data.items.length > 0 && (
        <div className={isFetching ? "opacity-60" : ""}>
          <p className="mb-2 text-sm text-muted">
            {data.totalItems} {data.totalItems === 1 ? "customer" : "customers"}
          </p>
          <table className="hidden w-full border-collapse text-sm md:table">
            <thead>
              <tr className="border-b border-line text-left text-muted">
                <th className="py-2 pr-3 font-medium">Name</th>
                <th className="py-2 pr-3 font-medium">Phone</th>
                <th className="py-2 pr-3 font-medium">Email</th>
                <th className="py-2 pr-3 font-medium">Source</th>
                <th className="py-2 pr-3 font-medium">Status</th>
                <th className="py-2 text-right font-medium">Orders</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((c) => (
                <tr key={c.accountId} className={`${clickableRow} border-b border-line`}>
                  <td className="py-2 pr-3">
                    <Link href={`/admin/customers/${c.accountId}`} className={rowLink}>
                      {c.name || "(no name)"}
                    </Link>
                  </td>
                  <td className="py-2 pr-3">{c.phone ? formatPhone(c.phone) : "—"}</td>
                  <td className="py-2 pr-3">{c.email ?? "—"}</td>
                  <td className="py-2 pr-3">{sourceText(c.source)}</td>
                  <td className="py-2 pr-3">
                    <CustomerStatus status={c.userStatus} />
                  </td>
                  <td className="py-2 text-right">{c.orderCount}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <ul className="flex flex-col gap-3 md:hidden">
            {data.items.map((c) => (
              <li key={c.accountId}>
                <Link href={`/admin/customers/${c.accountId}`} className="block rounded-[8px] border border-line p-3 hover:border-brand">
                  <div className="flex items-start justify-between gap-2">
                    <p className="font-semibold">{c.name || "(no name)"}</p>
                    <CustomerStatus status={c.userStatus} />
                  </div>
                  <p className="text-sm text-muted">{c.email ?? "—"}</p>
                  <p className="text-sm text-muted">
                    {c.phone ? formatPhone(c.phone) : "No phone"} · {c.orderCount} orders
                  </p>
                </Link>
              </li>
            ))}
          </ul>
          {data.totalPages > 1 && (
            <nav aria-label="Pages" className="mt-6 flex items-center justify-center gap-2">
              <button type="button" className={`${cell} text-brand hover:bg-grey disabled:text-muted`} disabled={page <= 1}
                onClick={() => setPage(page - 1)}>
                Previous
              </button>
              <span className="text-sm text-muted">
                Page {data.page} of {data.totalPages}
              </span>
              <button type="button" className={`${cell} text-brand hover:bg-grey disabled:text-muted`}
                disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>
                Next
              </button>
            </nav>
          )}
        </div>
      )}
    </div>
  );
}
