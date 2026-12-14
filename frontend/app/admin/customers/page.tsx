import type { Metadata } from "next";
import { CustomersView } from "@/features/admin/customers/CustomersView";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Customers" };

export default function AdminCustomersPage() {
  return <CustomersView />;
}
