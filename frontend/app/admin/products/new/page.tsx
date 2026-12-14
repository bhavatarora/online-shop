import type { Metadata } from "next";
import { NewProduct } from "@/features/admin/products/NewProduct";

export const metadata: Metadata = { title: "New product" };

export default function NewProductPage() {
  return <NewProduct />;
}
