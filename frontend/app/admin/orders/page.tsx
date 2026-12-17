import type { Metadata } from "next";
import { AdminOrdersView } from "@/features/admin/orders/AdminOrdersView";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Orders" };

export default function AdminOrdersPage() {
  return <AdminOrdersView />;
}
