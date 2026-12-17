import { request } from "@playwright/test";
import { E2E } from "../playwright.config";
import { apiAs, findProduct, send } from "./helpers";

/**
 * Makes the e2e shop ready, whatever earlier runs left: an empty mailbox, Ravi not blocked, with an address we deliver
 * to and an empty cart, and enough stock of the products the flows buy.
 */
export default async function globalSetup() {
  const mailpit = await request.newContext();
  await mailpit.delete(`${E2E.mailpit}/api/v1/messages`);

  const admin = await apiAs("admin");
  const ravisRow = ((await (await admin.get("/api/v1/admin/customers?q=ravi@example.com")).json()).items as
    { accountId: string; email?: string; userStatus?: string }[]).find((c) => c.email === "ravi@example.com");
  if (ravisRow?.userStatus === "BLOCKED") {
    await send(admin, "POST", `/api/v1/admin/customers/${ravisRow.accountId}/unblock`, { reason: "Ready for the e2e flows" });
  }

  const pins = (await (await admin.get("/api/v1/admin/service-areas")).json()).items as { pinCode: string; active: boolean }[];
  let pin = pins.find((p) => p.active)?.pinCode;
  if (!pin) {
    pin = "560038";
    await send(admin, "POST", "/api/v1/admin/service-areas", { pinCodes: [pin], areaName: "Bengaluru" });
  }

  for (const kind of ["shirt", "simple"] as const) {
    const product = await findProduct(kind);
    for (const v of product.variants) {
      await send(admin, "POST", `/api/v1/admin/stock/${v.id}/entries`, { type: "RECEIVED", quantity: 20 },
        { "Idempotency-Key": crypto.randomUUID() });
    }
  }

  const ravi = await apiAs("ravi");
  const cart = await (await ravi.get("/api/v1/cart")).json();
  for (const item of cart.items as { variantId: string }[]) {
    await send(ravi, "DELETE", `/api/v1/cart/items/${item.variantId}`);
  }
  const addresses = (await (await ravi.get("/api/v1/addresses")).json()) as { id: string; pinCode: string }[];
  if (!addresses.some((a) => a.pinCode === pin)) {
    await send(ravi, "POST", "/api/v1/addresses", { recipientName: "Ravi Kumar", phone: "9876500001", line1: "12 Main Road",
      city: "Bengaluru", state: "KARNATAKA", pinCode: pin, isDefault: true });
  }
}
