import type { Metadata } from "next";
import { AdminOrdersView } from "@/features/admin/AdminOrdersView";
import { sampleAdminOrders, sampleAttentionCounts } from "@/lib/sample-data";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Orders" };

export default function AdminOrdersPage() {
  return <AdminOrdersView rows={sampleAdminOrders} counts={sampleAttentionCounts} />;
}
