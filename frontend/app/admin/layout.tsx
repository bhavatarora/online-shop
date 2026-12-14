import type { Metadata } from "next";
import { AdminShell } from "@/features/admin/AdminShell";
import { sampleShop } from "@/lib/sample-data";

export const metadata: Metadata = { title: { default: "Admin", template: `%s · Admin` }, robots: { index: false } };

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  return (
    <AdminShell shopName={sampleShop.name}>
      {children}
    </AdminShell>
  );
}
