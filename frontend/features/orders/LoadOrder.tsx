"use client";

import Link from "next/link";
import { ApiFailure } from "@/features/account/useAccount";
import { Loading } from "@/features/ui/Spinner";
import { useOrder, type Order } from "./useOrders";

/** The order for its details and its receipt, or what is wrong with it. */
export function LoadOrder({ n, children }: { n: string; children: (order: Order) => React.ReactNode }) {
  const { data, isPending, error } = useOrder(n);
  if (isPending) return <Loading>Loading the order…</Loading>;
  if (data) return <>{children(data)}</>;
  const unknown = error instanceof ApiFailure && error.error?.code === "NOT_FOUND";
  return (
    <div className="rounded-[8px] bg-grey px-4 py-12 text-center">
      <p className="text-lg font-medium">{unknown ? `You have no order ${n}.` : "Could not load the order. Please reload the page."}</p>
      <Link href="/orders" className="mt-2 inline-block text-brand hover:underline">My orders</Link>
    </div>
  );
}
