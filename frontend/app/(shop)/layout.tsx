import { KeepCampaign } from "@/features/checkout/KeepCampaign";
import { Footer } from "@/features/layout/Footer";
import { Header } from "@/features/layout/Header";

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
