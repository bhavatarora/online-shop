import type { Metadata } from "next";
import { Suspense } from "react";
import { Loading } from "@/features/ui/Spinner";
import { ContactDetails, InfoPage, reasonsText } from "@/features/info/InfoPage";
import { getShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Returns", alternates: { canonical: "/returns" } };

async function ReturnsContent() {
  const shop = await getShopInfo();
  const policy = shop.returnPolicy;
  return (
    <InfoPage title="Returns and refunds" updated="17 December 2026">
      {policy.accepted ? (
        <>
          <p>{policy.text}</p>
          <h2>When you can return an item</h2>
          <p>
            Within {policy.days} {policy.days === 1 ? "day" : "days"} of delivery, if the item is {reasonsText(shop)}. Each
            order keeps the policy that applied when it was placed; you see it on the order.
          </p>
          <h2>How to return it</h2>
          <p>Contact us with your order number and a photo of the problem. We tell you how to send the item back.</p>
          <ContactDetails shop={shop} />
          <h2>Your refund</h2>
          <p>
            Once we have received the item, we refund it to the way you paid: online payments go back to your account, and for
            cash orders we transfer the money. Your bank may take some days to show it.
          </p>
        </>
      ) : (
        <p>We do not accept returns at the moment. If something is wrong with your order, please contact us.</p>
      )}
    </InfoPage>
  );
}

export default function ReturnsPage() {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <ReturnsContent />
    </Suspense>
  );
}
