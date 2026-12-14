import { Suspense } from "react";
import type { Metadata } from "next";
import { RequireLogin } from "@/features/identity/RequireLogin";
import { ReceiptView } from "@/features/orders/ReceiptView";
import { Loading } from "@/features/ui/Spinner";
import { findShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Receipt", robots: { index: false } };

async function Content({ params }: { params: PageProps<"/orders/[n]/receipt">["params"] }) {
  const { n } = await params;
  return (
    <RequireLogin>
      <ReceiptView n={n} shop={await findShopInfo()} />
    </RequireLogin>
  );
}

export default function Page({ params }: PageProps<"/orders/[n]/receipt">) {
  return (
    <Suspense fallback={<Loading>Loading the order…</Loading>}>
      <Content params={params} />
    </Suspense>
  );
}
