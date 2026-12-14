import type { Metadata } from "next";
import { CheckoutView } from "@/features/checkout/CheckoutView";
import { sampleAddresses, sampleShop } from "@/lib/sample-data";

export const metadata: Metadata = { title: "Checkout", robots: { index: false } };

export default function CheckoutPage() {
  return (
    <>
      <h1 className="mb-6 text-[28px] font-semibold">Checkout</h1>
      <CheckoutView addresses={sampleAddresses} returnPolicy={sampleShop.returnPolicy} />
    </>
  );
}
