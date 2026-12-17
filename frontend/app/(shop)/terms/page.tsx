import type { Metadata } from "next";
import { Suspense } from "react";
import { Loading } from "@/features/ui/Spinner";
import Link from "next/link";
import { InfoPage, paymentText } from "@/features/info/InfoPage";
import { getShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Terms", alternates: { canonical: "/terms" } };

async function TermsContent() {
  const shop = await getShopInfo();
  return (
    <InfoPage title="Terms of sale" updated="17 December 2026">
      <p>These terms apply when you buy from {shop.name}.</p>
      <h2>Prices</h2>
      <p>Prices are in Indian rupees. The total at checkout, including delivery, is what you pay.</p>
      <h2>Your order</h2>
      <p>
        An order paid online is confirmed when the payment arrives. A cash order is confirmed by us; you can cancel an order
        yourself until it is packed. {paymentText(shop)}
      </p>
      <h2>Delivery and returns</h2>
      <p>
        See <Link href="/delivery" className="text-brand underline">Delivery</Link> and{" "}
        <Link href="/returns" className="text-brand underline">Returns</Link>.
      </p>
    </InfoPage>
  );
}

export default function TermsPage() {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <TermsContent />
    </Suspense>
  );
}
