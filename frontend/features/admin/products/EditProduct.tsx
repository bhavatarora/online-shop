"use client";

import { ProductFormView } from "@/features/admin/ProductFormView";
import { ApiFailure } from "@/features/account/useAccount";
import { useProduct } from "./useProducts";
import { Loading } from "@/features/ui/Spinner";

export function EditProduct({ id }: { id: string }) {
  const { data, isPending, error } = useProduct(id);
  if (isPending) return <Loading>Loading the product…</Loading>;
  if (!data) {
    const notFound = error instanceof ApiFailure && error.error?.code === "NOT_FOUND";
    return <p className="text-problem">{notFound ? "This product does not exist." : "Could not load the product."}</p>;
  }
  return <ProductFormView key={data.id ?? "new"} initial={data} />;
}
