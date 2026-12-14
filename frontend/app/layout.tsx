import type { Metadata, Viewport } from "next";
import { Hind } from "next/font/google";
import "./globals.css";
import { Providers } from "@/features/identity/Providers";
import { sampleShop } from "@/lib/sample-data";

// Hind, hosted with the app: weights 400, 500 and 600.
const hind = Hind({
  weight: ["400", "500", "600"],
  subsets: ["latin", "devanagari"],
  display: "swap",
  variable: "--font-hind",
});

export const metadata: Metadata = {
  title: { default: sampleShop.name, template: `%s · ${sampleShop.name}` },
  description: `${sampleShop.name} online shop`,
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
