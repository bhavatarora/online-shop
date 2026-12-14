import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ProductDetails } from "@/features/catalogue/ProductDetails";
import { findSampleProduct, sampleProducts, sampleShop } from "@/lib/sample-data";
import { Loading } from "@/features/ui/Spinner";

export function generateStaticParams() {
  return sampleProducts.map((p) => ({ slug: p.slug }));
}

export async function generateMetadata({ params }: PageProps<"/products/[slug]">): Promise<Metadata> {
  const { slug } = await params;
  return { title: findSampleProduct(slug)?.name ?? "Product not found" };
}

async function ProductContent({ params }: { params: PageProps<"/products/[slug]">["params"] }) {
  const { slug } = await params;
  const product = findSampleProduct(slug);
  if (!product) notFound();
  return (
    <>
      <nav aria-label="Breadcrumb" className="mb-4 text-sm text-muted">
        <Link href="/products" className="hover:text-brand">
          All products
        </Link>
        <span aria-hidden="true"> / </span>
        <span>{product.name}</span>
      </nav>
      <ProductDetails product={product} returnPolicy={sampleShop.returnPolicy} />
    </>
  );
}

export default function ProductPage({ params }: PageProps<"/products/[slug]">) {
  return (
    <Suspense fallback={<Loading>Loading the product…</Loading>}>
      <ProductContent params={params} />
    </Suspense>
  );
}
