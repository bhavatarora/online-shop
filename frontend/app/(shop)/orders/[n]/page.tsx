import { Suspense } from "react";
import type { Metadata } from "next";
import { RequireLogin } from "@/features/identity/RequireLogin";
import { OrderView } from "@/features/orders/OrderView";
import { Loading } from "@/features/ui/Spinner";
import { findShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Order details", robots: { index: false } };

async function Content({ params }: { params: PageProps<"/orders/[n]">["params"] }) {
  const { n } = await params;
  return (
    <RequireLogin>
      <OrderView n={n} shop={await findShopInfo()} />
    </RequireLogin>
  );
}

export default function Page({ params }: PageProps<"/orders/[n]">) {
  return (
    <Suspense fallback={<Loading>Loading the order…</Loading>}>
      <Content params={params} />
    </Suspense>
  );
}
