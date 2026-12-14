import type { Metadata } from "next";
import { CartView } from "@/features/cart/CartView";

export const metadata: Metadata = { title: "Cart", robots: { index: false } };

export default function CartPage() {
  return (
    <>
      <h1 className="mb-6 text-[28px] font-semibold">Cart</h1>
      <CartView />
    </>
  );
}
