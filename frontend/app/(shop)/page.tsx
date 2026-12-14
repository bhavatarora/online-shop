import Link from "next/link";
import { ProductGrid } from "@/features/catalogue/ProductCard";
import { sampleHome } from "@/lib/sample-data";

/** Home: featured and newest products; empty sections are hidden. */
export default function Home() {
  const { featured, newest } = sampleHome;
  return (
    <div className="flex flex-col gap-12">
      {featured.length > 0 && (
        <section aria-labelledby="featured">
          <div className="mb-4 flex items-baseline justify-between gap-4">
            <h1 id="featured" className="text-[28px] font-semibold">
              Featured
            </h1>
            <Link href="/products" className="text-brand hover:underline">
              See all products
            </Link>
          </div>
          <ProductGrid cards={featured} />
        </section>
      )}
      {newest.length > 0 && (
        <section aria-labelledby="newest">
          <h2 id="newest" className="mb-4 text-2xl font-semibold">
            New in
          </h2>
          <ProductGrid cards={newest} />
        </section>
      )}
    </div>
  );
}
