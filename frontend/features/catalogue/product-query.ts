import type { ProductSort } from "@/lib/api/shop";

export type ProductQuery = { q: string; sort: ProductSort; inStock: boolean; page: number };
type Address = Record<string, string | string[] | undefined>;

const SORTS: ProductSort[] = ["newest", "price_asc", "price_desc"];
const MAX_PAGE = 100_000;

/** Anyone can type anything into the address; what makes no sense is ignored. */
export function readQuery(address: Address): ProductQuery {
  const text = (name: string) => {
    const value = address[name];
    return (Array.isArray(value) ? value[0] : value) ?? "";
  };
  const page = Number(text("page"));
  return {
    q: text("q").trim().slice(0, 100),
    sort: SORTS.find((s) => s === text("sort")) ?? "newest",
    inStock: text("inStock") === "true",
    page: Number.isInteger(page) && page >= 1 && page <= MAX_PAGE ? page : 1,
  };
}

/** The shortest address for a page of results. */
export function productsHref({ q, sort, inStock, page }: ProductQuery): string {
  const p = new URLSearchParams();
  if (q) p.set("q", q);
  if (sort !== "newest") p.set("sort", sort);
  if (inStock) p.set("inStock", "true");
  if (page > 1) p.set("page", String(page));
  return `/products${p.size ? `?${p}` : ""}`;
}
