import { Suspense } from "react";
import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ProductFormView } from "@/features/admin/ProductFormView";
import { sampleProductForm, sampleProducts } from "@/lib/sample-data";

export const metadata: Metadata = { title: "Edit product" };

export function generateStaticParams() {
  return sampleProducts.map((p) => ({ id: p.id }));
}

async function EditProductContent({ params }: { params: PageProps<"/admin/products/[id]">["params"] }) {
  const { id } = await params;
  const form = sampleProductForm(id);
  if (!form) notFound();
  const images = sampleProducts.find((p) => p.id === id)?.images ?? [];
  return <ProductFormView initial={form} images={images} />;
}

export default function EditProductPage({ params }: PageProps<"/admin/products/[id]">) {
  return (
    <Suspense fallback={<p className="text-muted">Loading the product…</p>}>
      <EditProductContent params={params} />
    </Suspense>
  );
}
