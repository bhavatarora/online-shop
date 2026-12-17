import { expect, test, type Page } from "@playwright/test";
import {
  adminPhone, adminStep, apiAs, available, deliveredCashOrder, emailsFor, findProduct, loginAs, orderNumberOf,
} from "./helpers";

/** Text taken literally inside a regular expression. */
const literally = (text: string) => text.replace(/[.*+?^${}()|[\]\\]/g, (c) => `\\${c}`);

/** Book, pick up and deliver from the admin's order page. */
async function shipAndDeliver(admin: Page) {
  await adminStep(admin, "Book parcel", async (p) => {
    await p.getByLabel("Courier").fill("Delhivery");
    await p.getByLabel("Tracking number").fill("DL-E2E-1");
  });
  await expect(admin.getByText("Booked · Delhivery · DL-E2E-1")).toBeVisible();
  await adminStep(admin, "Picked up by the courier", async () => {});
  await expect(admin.getByText("Shipped", { exact: true }).first()).toBeVisible();
  await adminStep(admin, "Mark as delivered", async () => {});
  await expect(admin.getByText("Delivered", { exact: true }).first()).toBeVisible();
}

/** Ravi's checkout with his saved address, paying the given way; the order number. */
async function checkout(page: Page, way: "Pay online" | "Cash on delivery"): Promise<string> {
  await page.goto("/checkout");
  await page.getByText(way, { exact: true }).click();
  await page.getByRole("button", { name: /^Place order/ }).click();
  if (way === "Pay online") {
    await page.waitForURL(/\/api\/v1\/dev\/pay\//);
    await page.locator('button[value="pay"]').click();
  }
  await page.waitForURL(/\/orders\/[\d-]+\/result/);
  return orderNumberOf(page.url());
}

test("1. A visitor adds a shirt, logs in, pays online; the admin ships it; Ravi sees every step and email", async ({ page, browser }) => {
  const shirt = await findProduct("shirt");
  const variant = shirt.variants.find((v) => v.inStock)!;
  const colour = shirt.colours.find((c) => c.id === variant.colourId)!;
  const size = shirt.sizes.find((s) => s.id === variant.sizeId)!;

  await page.goto(`/products/${shirt.slug}`);
  await page.getByRole("button", { name: colour.value, exact: true }).click();
  await page.getByRole("button", { name: size.value, exact: true }).click();
  await page.getByRole("button", { name: "Add to cart" }).click();
  await expect(page.getByText(/^Added to cart/)).toBeVisible();

  await page.getByRole("link", { name: "Log in" }).click();
  await page.getByRole("link", { name: "Continue with Google" }).click();
  await page.locator('button[value="ravi"]').click();
  await page.goto("/cart");
  await expect(page.getByText(shirt.name).first()).toBeVisible(); // the visitor's cart came along

  const n = await checkout(page, "Pay online");
  await expect(page.getByText("Thank you, your order is confirmed")).toBeVisible();

  const admin = await adminPhone(browser);
  await admin.goto(`/admin/orders/${n}`);
  await adminStep(admin, "Mark as packed");
  await expect(admin.getByText("Packed", { exact: true }).first()).toBeVisible();
  await shipAndDeliver(admin);

  await page.goto(`/orders/${n}`);
  for (const status of ["Confirmed", "Packed", "Shipped", "Delivered"]) {
    await expect(page.getByText(status, { exact: true }).first()).toBeVisible();
  }
  await expect.poll(() => emailsFor(n), { timeout: 30_000 }).toEqual(expect.arrayContaining([
    "ravi@example.com: Order confirmed · HappyBag",
    "ravi@example.com: Order shipped · HappyBag",
    "ravi@example.com: Order delivered · HappyBag",
    "admin@example.com: New order · HappyBag",
  ]));
});

test("2. A cash order is confirmed, delivered, and the courier's money is received", async ({ page, browser }) => {
  const item = await findProduct("simple");
  await loginAs(page, "ravi", `/products/${item.slug}`);
  await page.getByRole("button", { name: "Add to cart" }).click();
  await expect(page.getByText(/^Added to cart/)).toBeVisible();
  const n = await checkout(page, "Cash on delivery");
  await expect(page.getByText("Thank you, we have received your order")).toBeVisible();

  const admin = await adminPhone(browser);
  await admin.goto(`/admin/orders/${n}`);
  await adminStep(admin, "Confirm order");
  await expect(admin.getByText("Confirmed", { exact: true }).first()).toBeVisible();
  await adminStep(admin, "Mark as packed");
  await shipAndDeliver(admin);
  await expect(admin.getByText("Cash on delivery: Collected by the courier")).toBeVisible();
  await adminStep(admin, "Courier paid the cash", async (p) => {
    await p.getByLabel("Reference of the courier's payment").fill("Delhivery remittance 77");
  }, "Courier paid the cash");
  await expect(admin.getByText("Cash on delivery: Received from the courier")).toBeVisible();
});

test("3. A paid order is cancelled: the stock comes back and the refund is sent", async ({ page }) => {
  const item = await findProduct("simple");
  const adminApi = await apiAs("admin");
  const before = await available(adminApi, item.variants[0].id);

  await loginAs(page, "ravi", `/products/${item.slug}`);
  await page.getByRole("button", { name: "Add to cart" }).click();
  await expect(page.getByText(/^Added to cart/)).toBeVisible();
  const n = await checkout(page, "Pay online");
  await expect(page.getByText("Thank you, your order is confirmed")).toBeVisible();
  expect(await available(adminApi, item.variants[0].id)).toBe(before - 1);

  await page.goto(`/orders/${n}`);
  await page.getByRole("button", { name: "Cancel order" }).click();
  await page.getByRole("button", { name: "Yes, cancel the order" }).click();
  await expect(page.getByText("Cancelled", { exact: true }).first()).toBeVisible();
  expect(await available(adminApi, item.variants[0].id)).toBe(before);

  // The refund goes to the payment provider in the background, and the shop asks again a minute later whether it was
  // sent; the page shows it then.
  await expect.poll(async () => {
    await page.reload();
    // The order loads in the browser after the page; wait for it before looking.
    await expect(page.getByRole("heading", { name: "Returns and refunds" })).toBeVisible();
    return page.getByText(/Refund of .*: sent/).isVisible();
  }, { timeout: 120_000, intervals: [5_000] }).toBe(true);
});

test("4. The admin enters a WhatsApp order for a new customer, with a discount", async ({ browser }) => {
  const item = await findProduct("simple");
  const pin = (await (await (await apiAs("admin")).get("/api/v1/admin/service-areas")).json()).items
    .find((a: { active: boolean }) => a.active).pinCode as string;
  const admin = await adminPhone(browser);
  await admin.goto("/admin/orders/new");
  await admin.getByText("New customer", { exact: true }).click();
  await admin.getByLabel("Name", { exact: true }).fill("Meena Iyer");
  await admin.getByLabel(/^Mobile number/).first().fill("9845012345");
  await admin.getByLabel("Search products by name or SKU").fill(item.name);
  await admin.getByLabel("Search products by name or SKU").press("Enter");
  await admin.getByRole("button", { name: new RegExp(`^${literally(item.name)}.*Add$`) }).click();
  await admin.getByLabel("Full name").fill("Meena Iyer");
  await admin.getByLabel(/^Mobile number \(10 digits\)/).last().fill("9845012345");
  await admin.getByLabel("House number and street").fill("4 Lake View");
  await admin.getByLabel("City or town").fill("Bengaluru");
  await admin.getByLabel("PIN code").fill(pin);
  await admin.getByLabel("State").selectOption("KARNATAKA");
  await admin.getByLabel(/^Discount in rupees/).fill("50");
  await admin.getByLabel("Reason for the discount").fill("Regular WhatsApp customer");
  await expect(admin.getByText("−₹50").first()).toBeVisible();
  await admin.getByRole("button", { name: "Place order" }).click();

  await admin.waitForURL(/\/admin\/orders\/[\d-]+$/);
  await expect(admin.getByText("Confirmed", { exact: true }).first()).toBeVisible();
  await expect(admin.getByText(/WhatsApp/).first()).toBeVisible();
  await expect(admin.getByText("Discount (Regular WhatsApp customer)")).toBeVisible();
  await expect(admin.getByRole("link", { name: "Meena Iyer" })).toBeVisible();
});

test("5. A defective item is returned and refunded", async ({ page, browser }) => {
  const item = await findProduct("simple");
  const n = await deliveredCashOrder(await apiAs("ravi"), await apiAs("admin"), item.variants[0].id);

  const admin = await adminPhone(browser);
  await admin.goto(`/admin/orders/${n}`);
  await adminStep(admin, "Record a return", async (p) => {
    await p.locator('input[type="number"]').first().fill("1");
    await p.getByLabel("Reason").selectOption("DEFECTIVE");
    await p.getByLabel(/^What is wrong/).fill("Zip broken");
  });
  await expect(admin.getByText("Defective · Recorded")).toBeVisible();
  await adminStep(admin, "Approve");
  await adminStep(admin, "Items received");
  await adminStep(admin, "Accept and refund", async () => {}, "Accept and refund");
  await expect(admin.getByText("Defective · Accepted")).toBeVisible();
  await adminStep(admin, "Mark as transferred", async (p) => {
    await p.getByLabel("Reference of your bank transfer").fill("UPI 99812");
  }, "Mark as transferred");
  await expect(admin.getByText("Return: Sent")).toBeVisible();

  await loginAs(page, "ravi", `/orders/${n}`);
  await expect(page.getByText(/Refund of .*: sent/)).toBeVisible();
});
