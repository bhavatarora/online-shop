import type { Metadata } from "next";
import { ProductFormView } from "@/features/admin/ProductFormView";
import { emptyProductForm } from "@/lib/sample-data";

export const metadata: Metadata = { title: "New product" };

export default function NewProductPage() {
  return <ProductFormView initial={emptyProductForm} images={[]} />;
}
