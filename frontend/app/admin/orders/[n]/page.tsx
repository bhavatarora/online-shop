import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminOrderView } from "@/features/admin/orders/AdminOrderView";
import { Loading } from "@/features/ui/Spinner";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Order" };

async function Order({ params }: { params: PageProps<"/admin/orders/[n]">["params"] }) {
  const { n } = await params;
  return <AdminOrderView number={n} />;
}

export default function AdminOrderPage({ params }: PageProps<"/admin/orders/[n]">) {
  return (
    <Suspense fallback={<Loading>Loading the order…</Loading>}>
      <Order params={params} />
    </Suspense>
  );
}
