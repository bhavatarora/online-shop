import type { Metadata } from "next";
import { EMPTY_PRODUCT, ProductFormView } from "@/features/admin/ProductFormView";

export const metadata: Metadata = { title: "New product" };

export default function NewProductPage() {
  return <ProductFormView initial={EMPTY_PRODUCT} />;
}
