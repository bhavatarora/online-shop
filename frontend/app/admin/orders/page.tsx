import type { Metadata } from "next";
import { AdminOrdersView } from "@/features/admin/AdminOrdersView";
import { sampleAdminOrders, sampleAttentionCounts } from "@/lib/sample-data";

export const metadata: Metadata = { title: "Orders" };

export default function AdminOrdersPage() {
  return <AdminOrdersView rows={sampleAdminOrders} counts={sampleAttentionCounts} />;
}
