import type { Metadata } from "next";
import { ProductsView } from "@/features/admin/products/ProductsView";

export const metadata: Metadata = { title: "Products" };

export default function AdminProductsPage() {
  return <ProductsView />;
}
