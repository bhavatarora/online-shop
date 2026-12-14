import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ProductDetails } from "@/features/catalogue/ProductDetails";
import { Loading } from "@/features/ui/Spinner";
import { getProduct, getShopInfo } from "@/lib/api/shop";

export async function generateMetadata({ params }: PageProps<"/products/[slug]">): Promise<Metadata> {
  const { slug } = await params;
  // If the backend cannot be reached, the page itself shows the error.
  const product = await getProduct(slug).catch(() => null);
  return { title: product?.name ?? "Product" };
}

async function ProductContent({ params }: { params: PageProps<"/products/[slug]">["params"] }) {
  const { slug } = await params;
  const [product, shop] = await Promise.all([getProduct(slug), getShopInfo()]);
  if (!product) notFound();
  return (
    <>
      <nav aria-label="Breadcrumb" className="mb-4 text-sm break-words text-muted">
        <Link href="/products" className="hover:text-brand">
          All products
        </Link>
        <span aria-hidden="true"> / </span>
        <span>{product.name}</span>
      </nav>
      <ProductDetails key={product.id} product={product} returnPolicy={shop.returnPolicy} />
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
