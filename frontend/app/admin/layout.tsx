import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminShell } from "@/features/admin/AdminShell";
import { sampleShop } from "@/lib/sample-data";

export const metadata: Metadata = { title: { default: "Admin", template: `%s · Admin` }, robots: { index: false } };

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  // The admin pages depend on the address and the login, so they render in the browser behind this boundary.
  return (
    <Suspense fallback={<p className="p-8 text-muted">Loading…</p>}>
      <AdminShell shopName={sampleShop.name}>{children}</AdminShell>
    </Suspense>
  );
}
