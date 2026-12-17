import type { MetadataRoute } from "next";
import { publicUrl } from "@/lib/site";

/** Personal and admin pages are not for search engines; product searches neither. */
export default function robots(): MetadataRoute.Robots {
  return {
    rules: {
      userAgent: "*",
      allow: "/",
      disallow: ["/admin", "/account", "/cart", "/checkout", "/orders", "/login", "/api/", "/products?q="],
    },
    sitemap: `${publicUrl}/sitemap.xml`,
  };
}
