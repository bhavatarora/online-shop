import type { Schemas } from "@/lib/api/client";
import { formatRupees } from "@/lib/format";

export type ShopInfo = Schemas["ShopInfo"];

/**
 * The frame of an information page. The texts are drafts: they are marked, so the owner replaces them before real
 * customers; the numbers and contact details always come from the settings.
 */
export function InfoPage({ title, updated, children }: { title: string; updated: string; children: React.ReactNode }) {
  return (
    <article className="mx-auto flex max-w-2xl flex-col gap-4 leading-relaxed">
      <p className="rounded-[8px] bg-[#fbf1dd] px-3 py-2 text-sm text-waiting">
        Draft text: to be replaced by the shop owner before real customers.
      </p>
      <h1 className="text-[28px] font-semibold">{title}</h1>
      <p className="text-sm text-muted">Last updated {updated}</p>
      <div className="flex flex-col gap-4 [&_h2]:mt-2 [&_h2]:text-xl [&_h2]:font-semibold [&_ul]:list-disc [&_ul]:pl-6">
        {children}
      </div>
    </article>
  );
}

export function ContactDetails({ shop }: { shop: ShopInfo }) {
  return (
    <ul>
      <li>
        Email: <a href={`mailto:${shop.email}`} className="text-brand underline">{shop.email}</a>
      </li>
      <li>
        Phone: <a href={`tel:${shop.phone.replace(/\s/g, "")}`} className="text-brand underline">{shop.phone}</a>
      </li>
      <li>Address: {shop.address}</li>
    </ul>
  );
}

export const deliveryText = (shop: ShopInfo) =>
  shop.delivery.chargePaise === 0
    ? "Delivery is free."
    : `Delivery costs ${formatRupees(shop.delivery.chargePaise)}, and it is free for orders of ${formatRupees(shop.delivery.freeFromPaise)} or more.`;

export const paymentText = (shop: ShopInfo) => {
  const ways = shop.paymentMethods.map((m) => (m === "ONLINE" ? "online (UPI, cards, net banking)" : "cash on delivery"));
  return ways.length === 0 ? "Payment options will be shown at checkout." : `You can pay ${ways.join(" or ")}.`;
};

export const reasonsText = (shop: ShopInfo) =>
  shop.returnPolicy.reasons
    .map((r) => ({ DEFECTIVE: "defective", DAMAGED: "damaged in transit", WRONG_ITEM: "not what you ordered" })[r])
    .join(", ");
