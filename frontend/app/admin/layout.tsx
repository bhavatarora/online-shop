import type { Metadata } from "next";
import { headers } from "next/headers";
import { Suspense } from "react";
import { AdminShell } from "@/features/admin/AdminShell";
import { cachedShop, findShopInfo } from "@/lib/api/shop";
import { Loading } from "@/features/ui/Spinner";
import { publicUrl as fallbackPublicUrl } from "@/lib/site";

export async function generateMetadata(): Promise<Metadata> {
  const host = (await headers()).get("x-shop-host");
  const shop = await cachedShop(host);
  return {
    metadataBase: new URL(shop?.publicUrl ?? fallbackPublicUrl),
    title: { default: "Admin", template: `%s · Admin` },
    robots: { index: false },
  };
}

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
