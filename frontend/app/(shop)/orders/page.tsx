import type { Metadata } from "next";
import { RequireLogin } from "@/features/identity/RequireLogin";
import { OrdersView } from "@/features/orders/OrdersView";

export const metadata: Metadata = { title: "My orders", robots: { index: false } };

export default function OrdersPage() {
  return (
    <>
      <h1 className="mb-6 text-[28px] font-semibold">My orders</h1>
      <RequireLogin>
        <OrdersView />
      </RequireLogin>
    </>
  );
}
