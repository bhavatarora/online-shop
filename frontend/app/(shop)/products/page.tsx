import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { ProductGrid } from "@/features/catalogue/ProductCard";
import { outlineButton } from "@/features/ui/button";
import { Pagination } from "@/features/ui/Pagination";
import { searchSampleProducts } from "@/lib/sample-data";

export const metadata: Metadata = { title: "Products" };

const PAGE_SIZE = 24;
const SORTS = [
  { value: "newest", label: "Newest first" },
  { value: "price_asc", label: "Price: low to high" },
  { value: "price_desc", label: "Price: high to low" },
];

type Query = { q?: string; sort?: string; inStock?: string; page?: string };

async function Results({ searchParams }: { searchParams: Promise<Query> }) {
  const { q = "", sort = "newest", inStock, page: pageText } = await searchParams;
  const all = searchSampleProducts(q, sort, inStock === "true");
  const totalPages = Math.max(1, Math.ceil(all.length / PAGE_SIZE));
  const page = Math.min(Math.max(1, Number(pageText) || 1), totalPages);
  const cards = all.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE);
  const hrefFor = (n: number) => {
    const p = new URLSearchParams();
    if (q) p.set("q", q);
    if (sort !== "newest") p.set("sort", sort);
    if (inStock === "true") p.set("inStock", "true");
    if (n > 1) p.set("page", String(n));
    return `/products${p.size ? `?${p}` : ""}`;
  };

  return (
    <>
      <div className="mb-6 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-[28px] font-semibold">{q ? `Results for “${q}”` : "All products"}</h1>
          <p className="text-muted">
            {all.length} {all.length === 1 ? "product" : "products"}
          </p>
        </div>
        <form action="/products" className="flex flex-wrap items-center gap-3">
          {q && <input type="hidden" name="q" value={q} />}
          <label className="flex items-center gap-2">
            <span className="text-sm text-muted">Sort</span>
            <select name="sort" defaultValue={sort} className="min-h-11 rounded-[8px] border border-line bg-page px-2">
              {SORTS.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </select>
          </label>
          <label className="flex min-h-11 items-center gap-2">
            <input type="checkbox" name="inStock" value="true" defaultChecked={inStock === "true"} className="size-5 accent-[var(--brand)]" />
            In stock only
          </label>
          <button type="submit" className={outlineButton}>
            Show
          </button>
        </form>
      </div>

      {cards.length === 0 ? (
        <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
          <p className="text-lg font-medium">No products match “{q}”.</p>
          <p className="mt-1 text-muted">Try other words, or look through everything we sell.</p>
          <Link href="/products" className="mt-4 inline-block text-brand hover:underline">
            See all products
          </Link>
        </div>
      ) : (
        <ProductGrid cards={cards} />
      )}
      <Pagination page={page} totalPages={totalPages} hrefFor={hrefFor} />
    </>
  );
}

/** Product list: ?q, sort, inStock, page in the address. */
export default function ProductsPage({ searchParams }: PageProps<"/products">) {
  return (
    <Suspense fallback={<p className="text-muted">Loading products…</p>}>
      <Results searchParams={searchParams as Promise<Query>} />
    </Suspense>
  );
}
