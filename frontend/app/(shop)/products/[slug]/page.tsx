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
  if (!product) return { title: "Product" };
  const image = product.images[0];
  return {
    title: product.name,
    description: summary(product.description),
    alternates: { canonical: `/products/${product.slug}` },
    openGraph: {
      title: product.name,
      description: summary(product.description),
      images: image ? [{ url: `${image.baseUrl}/800.jpg`, alt: image.alt }] : [],
    },
  };
}

/** The first sentence or so of the description, for search results and shared links. */
function summary(text: string): string {
  const plain = text.replace(/\s+/g, " ").trim();
  return plain.length <= 160 ? plain : `${plain.slice(0, 157).replace(/\s+\S*$/, "")}…`;
}

/** What search engines read about the product: name, photos and the price in rupees, with whether it is in stock. */
function StructuredData({ product, baseUrl }: { product: NonNullable<Awaited<ReturnType<typeof getProduct>>>; baseUrl: string }) {
  const data = {
    "@context": "https://schema.org",
    "@type": "Product",
    name: product.name,
    description: summary(product.description),
    image: product.images.map((i) => `${baseUrl}${i.baseUrl}/800.jpg`),
    sku: product.id,
    offers: {
      "@type": "Offer",
      url: `${baseUrl}/products/${product.slug}`,
      priceCurrency: "INR",
      price: (product.pricePaise / 100).toFixed(2),
      availability: product.variants.some((v) => v.inStock) ? "https://schema.org/InStock" : "https://schema.org/OutOfStock",
    },
  };
  // The JSON is escaped where it could end the script element early.
  const json = JSON.stringify(data).replace(/</g, "\\u003c");
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: json }} />;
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
      <StructuredData product={product} baseUrl={shop.publicUrl} />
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
