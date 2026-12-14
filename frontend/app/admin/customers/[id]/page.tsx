import type { Metadata } from "next";
import { Suspense } from "react";
import { CustomerDetailView } from "@/features/admin/customers/CustomerDetailView";

export const metadata: Metadata = { title: "Customer" };

async function Customer({ params }: { params: PageProps<"/admin/customers/[id]">["params"] }) {
  const { id } = await params;
  return <CustomerDetailView accountId={id} />;
}

export default function AdminCustomerPage({ params }: PageProps<"/admin/customers/[id]">) {
  return (
    <Suspense fallback={<p className="text-muted">Loading the customer…</p>}>
      <Customer params={params} />
    </Suspense>
  );
}
