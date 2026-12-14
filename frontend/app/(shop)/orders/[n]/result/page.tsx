import { Suspense } from "react";
import type { Metadata } from "next";
import { RequireLogin } from "@/features/identity/RequireLogin";
import { ResultView } from "@/features/orders/ResultView";
import { Loading } from "@/features/ui/Spinner";

export const metadata: Metadata = { title: "Your order", robots: { index: false } };

async function Content({ params }: { params: PageProps<"/orders/[n]/result">["params"] }) {
  const { n } = await params;
  return (
    <RequireLogin>
      <ResultView n={n} />
    </RequireLogin>
  );
}

export default function Page({ params }: PageProps<"/orders/[n]/result">) {
  return (
    <Suspense fallback={<Loading>Loading the order…</Loading>}>
      <Content params={params} />
    </Suspense>
  );
}
