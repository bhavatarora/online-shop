import type { Metadata, Viewport } from "next";
import { Hind } from "next/font/google";
import "./globals.css";
import { Providers } from "@/features/identity/Providers";
import { publicUrl as fallbackPublicUrl } from "@/lib/site";

const hind = Hind({
  weight: ["400", "500", "600"],
  subsets: ["latin", "devanagari"],
  display: "swap",
  variable: "--font-hind",
});

/** The tenant-specific title comes from the layouts below; the root stays static for framework pages such as 404. */
export const metadata: Metadata = {
  metadataBase: new URL(fallbackPublicUrl),
  title: { default: "Online shop", template: "%s · Online shop" },
  description: "Online shop: clothing and everyday things, delivered across India. Pay online or cash on delivery.",
  applicationName: "Online shop",
  appleWebApp: { title: "Online shop", capable: true },
};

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
