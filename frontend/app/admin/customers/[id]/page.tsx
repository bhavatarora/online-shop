import type { Metadata } from "next";
import { Suspense } from "react";
import { CustomerDetailView } from "@/features/admin/customers/CustomerDetailView";
import { Loading } from "@/features/ui/Spinner";

export const metadata: Metadata = { title: "Customer" };

async function Customer({ params }: { params: PageProps<"/admin/customers/[id]">["params"] }) {
  const { id } = await params;
  return <CustomerDetailView accountId={id} />;
}

export default function AdminCustomerPage({ params }: PageProps<"/admin/customers/[id]">) {
  return (
    <Suspense fallback={<Loading>Loading the customer…</Loading>}>
      <Customer params={params} />
    </Suspense>
  );
}
