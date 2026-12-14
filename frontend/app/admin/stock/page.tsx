import type { Metadata } from "next";
import { StockView } from "@/features/admin/stock/StockView";

export const metadata: Metadata = { title: "Stock" };

export default function AdminStockPage() {
  return <StockView />;
}
