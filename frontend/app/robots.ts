import type { MetadataRoute } from "next";
import { headers } from "next/headers";
import { cachedShop } from "@/lib/api/shop";
import { publicUrl as fallbackPublicUrl } from "@/lib/site";

/** Personal and admin pages are not for search engines; product searches neither. */
export default async function robots(): Promise<MetadataRoute.Robots> {
  const host = (await headers()).get("x-shop-host");
  const base = (await cachedShop(host))?.publicUrl ?? fallbackPublicUrl;
  return {
    rules: {
      userAgent: "*",
      allow: "/",
      disallow: ["/admin", "/account", "/cart", "/checkout", "/orders", "/login", "/api/", "/products?q="],
    },
    sitemap: `${base}/sitemap.xml`,
  };
}
