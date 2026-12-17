import { expect, request, type APIRequestContext, type Browser, type Page } from "@playwright/test";
import { E2E } from "../playwright.config";

/** Logs in through the test login page, as the browser does: Log in, Continue with Google, choose the account. */
export async function loginAs(page: Page, account: "ravi" | "priya" | "admin", returnTo = "/") {
  await page.goto(`/login?returnTo=${encodeURIComponent(returnTo)}`);
  await page.getByRole("link", { name: "Continue with Google" }).click();
  await page.locator(`button[value="${account}"]`).click();
  await page.waitForURL((url) => !url.pathname.startsWith("/api/") && !url.pathname.startsWith("/login"));
}

/** A second phone, logged in as the admin. */
export async function adminPhone(browser: Browser): Promise<Page> {
  const context = await browser.newContext({ ...(await import("@playwright/test")).devices["Pixel 7"], baseURL: E2E.shop });
  const page = await context.newPage();
  await loginAs(page, "admin", "/admin/orders");
  return page;
}

/** The API as a logged-in user, for preparing data that a flow does not test. */
export async function apiAs(account: "ravi" | "priya" | "admin"): Promise<APIRequestContext> {
  const api = await request.newContext({ baseURL: E2E.shop });
  await api.get("/api/v1/me");
  await api.get("/api/v1/auth/google?returnTo=/", { maxRedirects: 0 });
  const xsrf = (await api.storageState()).cookies.find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
  await api.post("/api/v1/dev/google", { form: { choice: account }, headers: { "X-XSRF-TOKEN": xsrf }, maxRedirects: 0 });
  const me = await (await api.get("/api/v1/me")).json();
  expect(me.loggedIn, `${account} logged in`).toBe(true);
  return api;
}

/** Changes need the CSRF header, copied from its cookie as the browser does. */
export async function send(api: APIRequestContext, method: "POST" | "PUT" | "DELETE", path: string, data?: unknown,
  headers: Record<string, string> = {}) {
  const xsrf = (await api.storageState()).cookies.find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
  const response = await api.fetch(path, { method, data, headers: { "X-XSRF-TOKEN": xsrf, ...headers } });
  expect(response.status(), `${method} ${path}: ${await response.text()}`).toBeLessThan(300);
  return response.status() === 204 ? null : response.json();
}

type Product = { id: string; slug: string; name: string; sizes: { id: string; value: string }[]; colours: { id: string; value: string }[];
  variants: { id: string; sizeId?: string | null; colourId?: string | null; inStock: boolean }[] };

/** A published product: a shirt that comes in sizes and colours, or a simple one without options. */
export async function findProduct(kind: "shirt" | "simple"): Promise<Product> {
  const api = await request.newContext({ baseURL: E2E.shop });
  const cards = (await (await api.get("/api/v1/products?size=48")).json()).items as { slug: string; name: string }[];
  for (const card of cards) {
    const p = (await (await api.get(`/api/v1/products/${card.slug}`)).json()) as Product;
    const fits = kind === "shirt"
      ? /shirt/i.test(p.name) && p.sizes.length > 0 && p.colours.length > 0
      : p.sizes.length === 0 && p.colours.length === 0;
    if (fits) return p;
  }
  throw new Error(`No ${kind} product in the e2e shop`);
}

/** The order number from an address such as /orders/261217-1234/result. */
export const orderNumberOf = (url: string) => url.match(/\/orders\/([\d-]+)/)?.[1] ?? "";

/** The emails for an order in the e2e Mailpit, as "to: subject". */
export async function emailsFor(orderNumber: string): Promise<string[]> {
  const api = await request.newContext();
  const found = await (await api.get(`${E2E.mailpit}/api/v1/search?query=${encodeURIComponent(orderNumber)}`)).json();
  return (found.messages ?? []).map((m: { To: { Address: string }[]; Subject: string }) => `${m.To[0].Address}: ${m.Subject}`);
}

/** Available stock of a variant, from the admin's stock list. */
export async function available(admin: APIRequestContext, variantId: string): Promise<number> {
  const rows = (await (await admin.get("/api/v1/admin/stock?filter=ALL")).json()).items as { variantId: string; available: number }[];
  return rows.find((r) => r.variantId === variantId)?.available ?? -1;
}

/** The admin's step buttons on the order page, with their small forms where needed. */
export async function adminStep(page: Page, label: string, fill?: (page: Page) => Promise<void>, save = "Save") {
  await page.getByRole("button", { name: new RegExp(`^${label}`) }).click();
  if (fill) {
    await fill(page);
    await page.getByRole("button", { name: save, exact: true }).click();
  }
}

/** Places a cash order for Ravi through the API and takes it to delivered, for flows about what comes after. */
export async function deliveredCashOrder(ravi: APIRequestContext, admin: APIRequestContext, variantId: string): Promise<string> {
  await send(ravi, "PUT", `/api/v1/cart/items/${variantId}`, { quantity: 1 });
  const addresses = (await (await ravi.get("/api/v1/addresses")).json()) as { id: string }[];
  const quote = await send(ravi, "POST", "/api/v1/checkout/quote", { addressId: addresses[0].id });
  const placed = await send(ravi, "POST", "/api/v1/orders", { addressId: addresses[0].id, paymentMethod: "COD",
    expectedTotalPaise: quote.totalPaise }, { "Idempotency-Key": crypto.randomUUID() });
  const n = placed.orderNumber as string;
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata" }).format(new Date());
  for (const [step, body] of [["confirm"], ["pack"], ["book", { courierName: "Delhivery", trackingNumber: "DL-E2E" }],
    ["ship", { pickedUpAt: new Date(Date.now() - 60_000).toISOString() }], ["deliver", { deliveredOn: today }]] as const) {
    await send(admin, "POST", `/api/v1/admin/orders/${n}/${step}`, body);
  }
  return n;
}
