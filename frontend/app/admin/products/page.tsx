import type { Metadata } from "next";
import { ProductsView } from "@/features/admin/products/ProductsView";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Products" };

export default function AdminProductsPage() {
  return <ProductsView />;
}
