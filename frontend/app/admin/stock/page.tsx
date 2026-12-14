import type { Metadata } from "next";
import { StockView } from "@/features/admin/stock/StockView";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Stock" };

export default function AdminStockPage() {
  return <StockView />;
}
