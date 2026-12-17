/*
 * PROTOTYPE SAMPLE DATA. The only source of data for the pages not yet connected to
 * the API; nothing is saved. Each part is deleted when its page uses the real API.
 */
import type { ShopInfo } from "./types";

export const sampleShop: ShopInfo = {
  name: "HappyBag",
  email: "hello@happybag.example",
  phone: "+91 98765 43210",
  address: "Placeholder address, to be replaced by the owner",
  delivery: { chargePaise: 2000, freeFromPaise: 50000 },
  returnPolicy: {
    accepted: true,
    days: 7,
    reasons: ["DEFECTIVE", "DAMAGED", "WRONG_ITEM"],
    text:
      "We accept returns only for items that arrive defective, damaged or wrong. Contact us within 7 days of delivery with your order number and photos, and we will arrange a refund.",
  },
  paymentMethods: ["ONLINE", "COD"],
};
