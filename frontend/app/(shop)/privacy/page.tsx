import type { Metadata } from "next";
import { Suspense } from "react";
import { Loading } from "@/features/ui/Spinner";
import { ContactDetails, InfoPage } from "@/features/info/InfoPage";
import { getShopInfo } from "@/lib/api/shop";

export const metadata: Metadata = { title: "Privacy", alternates: { canonical: "/privacy" } };

async function PrivacyContent() {
  const shop = await getShopInfo();
  return (
    <InfoPage title="Privacy" updated="17 December 2026">
      <h2>What we keep</h2>
      <ul>
        <li>Your name and email from your Google login, and the phone number you give us.</li>
        <li>Your delivery addresses, your cart and your orders.</li>
        <li>The notifications we send you, and the items you asked us to tell you about.</li>
      </ul>
      <h2>What we use it for</h2>
      <p>
        Only to deliver your orders, tell you about them and answer you. We do not sell your data and use no outside
        trackers. Payments are handled by the payment provider; we never see your card details.
      </p>
      <h2>Deleting your account</h2>
      <p>
        You can delete your account under My account once no order, return or refund is open. Your personal data is then
        deleted; your past orders stay with us for our records, without your name.
      </p>
      <h2>Questions</h2>
      <ContactDetails shop={shop} />
    </InfoPage>
  );
}

export default function PrivacyPage() {
  return (
    <Suspense fallback={<Loading>Loading…</Loading>}>
      <PrivacyContent />
    </Suspense>
  );
}
