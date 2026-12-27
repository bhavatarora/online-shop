import type { Metadata } from "next";
import { headers } from "next/headers";
import { KeepCampaign } from "@/features/checkout/KeepCampaign";
import { Footer } from "@/features/layout/Footer";
import { Header } from "@/features/layout/Header";
import { cachedShop } from "@/lib/api/shop";
import { publicUrl as fallbackPublicUrl } from "@/lib/site";

/** The shop name comes from the settings, so it can change without a release. */
export async function generateMetadata(): Promise<Metadata> {
  const host = (await headers()).get("x-shop-host");
  const shop = await cachedShop(host);
  const name = shop?.name ?? "Online shop";
  return {
    metadataBase: new URL(shop?.publicUrl ?? fallbackPublicUrl),
    title: { default: name, template: `%s · ${name}` },
    description: `${name}: clothing and everyday things, delivered across India. Pay online or cash on delivery.`,
    applicationName: name,
    appleWebApp: { title: name, capable: true },
  };
}

export default function ShopLayout({ children }: LayoutProps<"/">) {
  return (
    <>
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:top-2 focus:left-2 focus:z-50 focus:bg-page focus:p-2">
        Skip to content
      </a>
      <KeepCampaign />
      <Header />
      <main id="main" className="mx-auto w-full max-w-[1200px] flex-1 px-4 py-6">
        {children}
      </main>
      <Footer />
    </>
  );
}
