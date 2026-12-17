import type { Metadata } from "next";
import { Suspense } from "react";
import { Loading } from "@/features/ui/Spinner";
import { ContactDetails, InfoPage } from "@/features/info/InfoPage";
import { getShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Contact", alternates: { canonical: "/contact" } };

async function ContactContent() {
  const shop = await getShopInfo();
  return (
    <InfoPage title="Contact us" updated="17 December 2026">
      <p>Questions about a product, your order or a return? We are happy to help.</p>
      <ContactDetails shop={shop} />
      <p>For an order, please tell us its number; you find it under My orders and in our emails.</p>
      <p>We answer on working days, usually within one day.</p>
    </InfoPage>
  );
}

export default function ContactPage() {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <ContactContent />
    </Suspense>
  );
}
