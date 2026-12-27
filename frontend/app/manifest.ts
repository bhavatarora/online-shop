import type { MetadataRoute } from "next";
import { headers } from "next/headers";
import { cachedShop } from "@/lib/api/shop";

/** Makes the shop installable on a phone's home screen; there is no offline mode. */
export default async function manifest(): Promise<MetadataRoute.Manifest> {
  const host = (await headers()).get("x-shop-host");
  const name = (await cachedShop(host))?.name ?? "Online shop";
  return {
    name,
    short_name: name,
    description: `${name}: clothing and everyday things, delivered across India.`,
    start_url: "/",
    scope: "/",
    display: "standalone",
    background_color: "#FFFFFF",
    theme_color: "#0F5B4F",
    icons: [
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png" },
      { src: "/icons/maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
