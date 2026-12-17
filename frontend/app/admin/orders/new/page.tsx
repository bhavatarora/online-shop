import type { Metadata } from "next";
import { NewOrderView } from "@/features/admin/orders/NewOrderView";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "New order" };

export default function NewAdminOrderPage() {
  return <NewOrderView />;
}
