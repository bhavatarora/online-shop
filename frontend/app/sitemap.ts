import type { MetadataRoute } from "next";
import { headers } from "next/headers";
import { cachedShop, getProductUrls } from "@/lib/api/shop";
import { publicUrl as fallbackPublicUrl } from "@/lib/site";

const PAGES = ["/", "/products", "/about", "/contact", "/delivery", "/returns", "/privacy", "/terms"];

/** The public pages and every published product, made on each request so a new product appears at once. */
export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const host = (await headers()).get("x-shop-host");
  const base = (await cachedShop(host))?.publicUrl ?? fallbackPublicUrl;
  const products: MetadataRoute.Sitemap = [];
  for (let page = 1, pages = 1; page <= pages; page++) {
    const found = await getProductUrls(page);
    pages = found.totalPages;
    products.push(...found.items.map((p) => ({ url: `${base}/products/${p.slug}`, lastModified: p.updatedAt })));
  }
  return [...PAGES.map((path) => ({ url: `${base}${path === "/" ? "" : path}` })), ...products];
}
