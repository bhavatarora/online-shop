/** The shop's public address, for canonical addresses, the sitemap and the manifest; the backend reads the same name. */
export const publicUrl = (process.env.SHOP_PUBLIC_URL ?? "http://localhost:3000").replace(/\/$/, "");
