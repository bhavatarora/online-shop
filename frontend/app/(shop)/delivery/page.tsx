import type { Metadata } from "next";
import { Suspense } from "react";
import { Loading } from "@/features/ui/Spinner";
import { InfoPage, deliveryText, paymentText } from "@/features/info/InfoPage";
import { getShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Delivery", alternates: { canonical: "/delivery" } };

async function DeliveryContent() {
  const shop = await getShopInfo();
  return (
    <InfoPage title="Delivery" updated="17 December 2026">
      <h2>Where we deliver</h2>
      <p>We deliver to the PIN codes our couriers serve. At checkout you see at once whether we deliver to your address.</p>
      <h2>What it costs</h2>
      <p>{deliveryText(shop)}</p>
      <h2>How long it takes</h2>
      <p>
        We pack orders on working days and hand them to the courier, usually within two days. You get a notification and an
        email with the courier and tracking number when your order is shipped.
      </p>
      <h2>Paying</h2>
      <p>{paymentText(shop)} Cash orders are confirmed by us before they are packed.</p>
    </InfoPage>
  );
}

export default function DeliveryPage() {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <DeliveryContent />
    </Suspense>
  );
}
