import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminShell } from "@/features/admin/AdminShell";
import { findShopInfo } from "@/lib/api/shop";
import { Loading } from "@/features/ui/Spinner";

export const metadata: Metadata = { title: { default: "Admin", template: `%s · Admin` }, robots: { index: false } };

async function Shell({ children }: { children: React.ReactNode }) {
  return <AdminShell shopName={(await findShopInfo())?.name ?? ""}>{children}</AdminShell>;
}

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  // The admin pages depend on the address and the login, so they render in the browser behind this boundary.
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <Shell>{children}</Shell>
    </Suspense>
  );
}
