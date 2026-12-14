import type { Metadata } from "next";
import Link from "next/link";
import { ProductPhoto } from "@/features/catalogue/ProductPhoto";
import { mainButton } from "@/features/ui/button";
import { formatDateTime, formatRupees } from "@/lib/format";
import { sampleAdminProducts } from "@/lib/sample-data";

export const metadata: Metadata = { title: "Products" };

/** Search, status filter and table come with real data in session 6; the prototype shows the table. */
export default function AdminProductsPage() {
  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-[28px] font-semibold">Products</h1>
        <Link href="/admin/products/new" className={mainButton}>
          New product
        </Link>
      </div>
      <ul className="flex flex-col divide-y divide-line border-y border-line">
        {sampleAdminProducts.map((p) => (
          <li key={p.id}>
            <Link href={`/admin/products/${p.id}`} className="flex items-center gap-4 py-2 hover:bg-grey">
              <span className="w-12 shrink-0">
                <ProductPhoto image={p.image} sizes="48px" small />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">{p.name}</span>
                <span className="block text-sm text-muted">Changed {formatDateTime(p.updatedAt)}</span>
              </span>
              <span className="hidden w-24 text-right sm:block">{formatRupees(p.pricePaise)}</span>
              <span className={`w-24 text-right text-sm font-medium ${p.status === "PUBLISHED" ? "text-good" : "text-muted"}`}>
                {p.status === "PUBLISHED" ? "Published" : "Draft"}
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}
