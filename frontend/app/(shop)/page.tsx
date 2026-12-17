import { Suspense } from "react";
import Link from "next/link";
import { ProductGrid } from "@/features/catalogue/ProductCard";
import { Loading } from "@/features/ui/Spinner";
import { getHome } from "@/lib/api/shop";
import type { Metadata } from "next";

async function HomeContent() {
  const { featured, newest } = await getHome();
  if (newest.length === 0) {
    return (
      <div className="rounded-[8px] bg-grey px-4 py-16 text-center">
        <h1 className="text-2xl font-semibold">Our first products are coming soon</h1>
        <p className="mt-1 text-muted">Please look in again in a little while.</p>
      </div>
    );
  }
  const sections = [
    { id: "featured", title: "Featured", cards: featured },
    { id: "newest", title: "New in", cards: newest },
  ].filter((s) => s.cards.length > 0);
  return (
    <div className="flex flex-col gap-12">
      {sections.map((s, i) => {
        const Heading = i === 0 ? "h1" : "h2";
        return (
          <section key={s.id} aria-labelledby={s.id}>
            <div className="mb-4 flex items-baseline justify-between gap-4">
              <Heading id={s.id} className={i === 0 ? "text-[28px] font-semibold" : "text-2xl font-semibold"}>
                {s.title}
              </Heading>
              {i === 0 && (
                <Link href="/products" className="text-brand hover:underline">
                  See all products
                </Link>
              )}
            </div>
            <ProductGrid cards={s.cards} />
          </section>
        );
      })}
    </div>
  );
}

export const metadata: Metadata = { alternates: { canonical: "/" } };

export default function Home() {
  return (
    <Suspense fallback={<Loading>Loading products…</Loading>}>
      <HomeContent />
    </Suspense>
  );
}
