import { connection } from "next/server";
import { cache } from "react";
import { serverApi, type Schemas } from "./client";

/* Reads for the public pages, which are Server Components. A failure is thrown and shown by app/(shop)/error.tsx. */

export type ProductSort = "newest" | "price_asc" | "price_desc";

/** Prices and stock must be current, so the pages are made for each request and never in advance. */
async function freshApi() {
  await connection();
  return serverApi();
}

function required<T>(data: T | undefined, status: number, what: string): T {
  if (data === undefined) throw new Error(`Could not load ${what}: status ${status}`);
  return data;
}

export async function getHome(): Promise<Schemas["Home"]> {
  const { data, response } = await (await freshApi()).GET("/api/v1/home");
  return required(data, response.status, "the home page");
}

export async function getProducts(query: { q?: string; sort: ProductSort; inStock: boolean; page: number }): Promise<Schemas["PageCard"]> {
  const { data, response } = await (await freshApi()).GET("/api/v1/products", { params: { query } });
  return required(data, response.status, "the products");
}

/** Null if there is no such published product. Asked once per page view, for the title and the content. */
export const getProduct = cache(async (slug: string): Promise<Schemas["Product"] | null> => {
  const { data, response } = await (await freshApi()).GET("/api/v1/products/{slug}", { params: { path: { slug } } });
  return response.status === 404 ? null : required(data, response.status, "the product");
});

export const getShopInfo = cache(async (): Promise<Schemas["ShopInfo"]> => {
  const { data, response } = await (await freshApi()).GET("/api/v1/shop-info");
  return required(data, response.status, "the shop details");
});

/** For the header and footer, which are shown even when the backend cannot be reached. */
export const findShopInfo = cache(() => getShopInfo().catch(() => null));

/** For the sitemap: the addresses of published products, 1,000 per page. */
export async function getProductUrls(page: number): Promise<Schemas["PageProductUrl"]> {
  const { data, response } = await (await freshApi()).GET("/api/v1/product-urls", { params: { query: { page } } });
  return required(data, response.status, "the product addresses");
}
