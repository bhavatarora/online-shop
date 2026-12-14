import type { Metadata } from "next";
import { Suspense } from "react";
import { EditProduct } from "@/features/admin/products/EditProduct";
import { Loading } from "@/features/ui/Spinner";

// The admin frame shows the page only after the login check, so Next.js cannot check it for instant navigation.
export const instant = false;

export const metadata: Metadata = { title: "Edit product" };

async function Product({ params }: { params: PageProps<"/admin/products/[id]">["params"] }) {
  const { id } = await params;
  return <EditProduct id={id} />;
}

export default function EditProductPage({ params }: PageProps<"/admin/products/[id]">) {
  return (
    <Suspense fallback={<Loading>Loading the product…</Loading>}>
      <Product params={params} />
    </Suspense>
  );
}
