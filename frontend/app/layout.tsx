import type { Metadata, Viewport } from "next";
import { Hind } from "next/font/google";
import "./globals.css";
import { Providers } from "@/features/identity/Providers";
import { findShopInfo } from "@/lib/api/shop";
import { publicUrl } from "@/lib/site";

const hind = Hind({
  weight: ["400", "500", "600"],
  subsets: ["latin", "devanagari"],
  display: "swap",
  variable: "--font-hind",
});

/** The shop name comes from the settings, so it can change without a release. */
export async function generateMetadata(): Promise<Metadata> {
  const name = (await findShopInfo())?.name ?? "Online shop";
  return {
    metadataBase: new URL(publicUrl),
    title: { default: name, template: `%s · ${name}` },
    description: `${name}: clothing and everyday things, delivered across India. Pay online or cash on delivery.`,
    applicationName: name,
    appleWebApp: { title: name, capable: true },
  };
}

export const viewport: Viewport = { themeColor: "#0F5B4F" };

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en-IN" className={`${hind.variable} h-full antialiased`}>
      <body className="flex min-h-full flex-col">
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
