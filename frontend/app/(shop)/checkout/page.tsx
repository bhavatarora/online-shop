import type { Metadata } from "next";
import { CheckoutView } from "@/features/checkout/CheckoutView";
import { RequireLogin } from "@/features/identity/RequireLogin";

export const metadata: Metadata = { title: "Checkout", robots: { index: false } };

export default function CheckoutPage() {
  return (
    <>
      <h1 className="mb-6 text-[28px] font-semibold">Checkout</h1>
      <RequireLogin>
        <CheckoutView />
      </RequireLogin>
    </>
  );
}
