import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { ProductGrid } from "@/features/catalogue/ProductCard";
import { productsHref, readQuery } from "@/features/catalogue/product-query";
import { outlineButton } from "@/features/ui/button";
import { Pagination } from "@/features/ui/Pagination";
import { Loading } from "@/features/ui/Spinner";
import { getProducts } from "@/lib/api/shop";

/** A search result is not a page of its own for search engines; the list itself is. */
export async function generateMetadata({ searchParams }: PageProps<"/products">): Promise<Metadata> {
  const { q } = readQuery(await searchParams);
  return {
    title: q ? `Results for “${q}”` : "All products",
    alternates: { canonical: "/products" },
    robots: q ? { index: false, follow: true } : undefined,
  };
}

const SORTS = [
  { value: "newest", label: "Newest first" },
  { value: "price_asc", label: "Price: low to high" },
  { value: "price_desc", label: "Price: high to low" },
];

async function Results({ searchParams }: { searchParams: PageProps<"/products">["searchParams"] }) {
  const query = readQuery(await searchParams);
  const { q, sort, inStock } = query;
  const found = await getProducts({ ...query, q: q || undefined });

  return (
    <>
      <div className="mb-6 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div className="min-w-0">
          <h1 className="text-[28px] font-semibold break-words">{q ? `Results for “${q}”` : "All products"}</h1>
          <p className="text-muted">
            {found.totalItems} {found.totalItems === 1 ? "product" : "products"}
          </p>
        </div>
        <form key={`${sort}-${inStock}`} action="/products" className="flex shrink-0 flex-wrap items-center gap-3">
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
            <input type="checkbox" name="inStock" value="true" defaultChecked={inStock} className="size-5 accent-[var(--brand)]" />
            In stock only
          </label>
          <button type="submit" className={outlineButton}>
            Show
          </button>
        </form>
      </div>

      {found.items.length > 0 ? (
        <ProductGrid cards={found.items} />
      ) : (
        <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
          <p className="text-lg font-medium break-words">
            {found.totalItems > 0
              ? "There are no more products on this page."
              : q
                ? `No products match “${q}”${inStock ? " and are in stock" : ""}.`
                : inStock
                  ? "Nothing is in stock right now."
                  : "Our first products are coming soon."}
          </p>
          {(q || inStock || found.totalItems > 0) && (
            <>
              {q && <p className="mt-1 text-muted">Try other words, or look through everything we sell.</p>}
              <Link href="/products" className="mt-4 inline-block text-brand hover:underline">
                See all products
              </Link>
            </>
          )}
        </div>
      )}
      <Pagination page={found.page} totalPages={found.totalPages} hrefFor={(page) => productsHref({ ...query, page })} />
    </>
  );
}

export default function ProductsPage({ searchParams }: PageProps<"/products">) {
  return (
    <Suspense fallback={<Loading>Loading products…</Loading>}>
      <Results searchParams={searchParams} />
    </Suspense>
  );
}
