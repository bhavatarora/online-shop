"use client";

import Link from "next/link";
import { useState } from "react";
import { mainButton } from "@/features/ui/button";
import { SearchIcon } from "@/features/ui/icons";
import { ProductPhoto } from "@/features/catalogue/ProductPhoto";
import { formatDateTime, formatRupees } from "@/lib/format";
import { useProducts, type ProductStatus } from "./useProducts";
import { Loading, Spinner } from "@/features/ui/Spinner";

const STATUS_TEXT: Record<ProductStatus, string> = { DRAFT: "Draft", PUBLISHED: "Published", ARCHIVED: "Archived" };
const cell = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3";

export function ProductsView() {
  const [typed, setTyped] = useState("");
  const [q, setQ] = useState("");
  const [status, setStatus] = useState<ProductStatus | "">("");
  const [page, setPage] = useState(1);
  const { data, isPending, isError, isFetching } = useProducts(q, status, page);

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-[28px] font-semibold">Products</h1>
        <Link href="/admin/products/new" className={mainButton}>New product</Link>
      </div>

      <div className="flex flex-wrap items-end gap-3">
        <form role="search" className="flex w-full sm:w-96"
          onSubmit={(e) => { e.preventDefault(); setQ(typed.trim()); setPage(1); }}>
          <label htmlFor="product-search" className="sr-only">Search by name, keyword or SKU</label>
          <input id="product-search" type="search" value={typed} onChange={(e) => setTyped(e.target.value)}
            placeholder="Name, keyword or SKU"
            className="min-h-11 w-full min-w-0 rounded-l-[8px] border border-r-0 border-line px-3 focus:border-brand focus:outline-none" />
          <button type="submit" aria-label="Search"
            className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
            {isFetching ? <Spinner /> : <SearchIcon className="size-5" />}
          </button>
        </form>
        <label className="flex flex-col text-sm">
          Status
          <select className="min-h-11 rounded-[8px] border border-line bg-page px-2" value={status}
            onChange={(e) => { setStatus(e.target.value as ProductStatus | ""); setPage(1); }}>
            <option value="">All</option>
            <option value="DRAFT">Draft</option>
            <option value="PUBLISHED">Published</option>
            <option value="ARCHIVED">Archived</option>
          </select>
        </label>
      </div>

      {isPending && <Loading>Loading products…</Loading>}
      {isError && <p className="text-problem">Could not load the products. Please reload.</p>}
      {data && data.items.length === 0 && (
        <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">
          {q || status ? "No products match." : "No products yet. Create the first one."}
        </p>
      )}
      {data && data.items.length > 0 && (
        <div className={isFetching ? "opacity-60" : ""}>
          <ul className="flex flex-col divide-y divide-line border-y border-line">
            {data.items.map((p) => (
              <li key={p.id}>
                <Link href={`/admin/products/${p.id}`} className="flex items-center gap-4 py-2 hover:bg-grey">
                  <span className="w-12 shrink-0">
                    <ProductPhoto image={p.image ?? null} sizes="48px" small />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-medium">{p.name}</span>
                    <span className="block text-sm text-muted">Changed {formatDateTime(p.updatedAt)}</span>
                  </span>
                  <span className="hidden w-24 text-right sm:block">{formatRupees(p.pricePaise)}</span>
                  <span className={`w-24 text-right text-sm font-medium ${p.status === "PUBLISHED" ? "text-good" : "text-muted"}`}>
                    {STATUS_TEXT[p.status]}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          {data.totalPages > 1 && (
            <nav aria-label="Pages" className="mt-6 flex items-center justify-center gap-2">
              <button type="button" className={`${cell} text-brand hover:bg-grey disabled:text-muted`} disabled={page <= 1} onClick={() => setPage(page - 1)}>Previous</button>
              <span className="text-sm text-muted">Page {data.page} of {data.totalPages}</span>
              <button type="button" className={`${cell} text-brand hover:bg-grey disabled:text-muted`} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
            </nav>
          )}
        </div>
      )}
    </div>
  );
}
