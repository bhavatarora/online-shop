import type { Metadata } from "next";
import { Suspense } from "react";
import { Loading } from "@/features/ui/Spinner";
import { InfoPage } from "@/features/info/InfoPage";
import { getShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "About us", alternates: { canonical: "/about" } };

async function AboutContent() {
  const shop = await getShopInfo();
  return (
    <InfoPage title={`About ${shop.name}`} updated="17 December 2026">
      <p>
        {shop.name} is a small shop from India that sells its own clothing and everyday things. We choose every product
        ourselves, pack every order by hand and deliver across the places listed at checkout.
      </p>
      <h2>What we care about</h2>
      <ul>
        <li>Honest prices: the price you see is the price you pay, and the delivery charge is shown before you order.</li>
        <li>Clear sizes and photos, so what arrives is what you expected.</li>
        <li>Quick answers: write or call us, and a person replies.</li>
      </ul>
    </InfoPage>
  );
}

export default function AboutPage() {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <AboutContent />
    </Suspense>
  );
}
