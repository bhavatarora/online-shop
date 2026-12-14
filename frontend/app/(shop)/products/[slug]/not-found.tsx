import Link from "next/link";
import { mainButton } from "@/features/ui/button";

export default function ProductNotFound() {
  return (
    <div className="rounded-[8px] bg-grey px-4 py-16 text-center">
      <h1 className="text-2xl font-semibold">We do not sell this product</h1>
      <p className="mt-1 mb-6 text-muted">It may have been taken out of the shop, or the address is wrong.</p>
      <Link href="/products" className={mainButton}>
        See all products
      </Link>
    </div>
  );
}
