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


export const sampleNotices = [
  {
    id: "n1",
    title: "Order shipped",
    body: "Your order 261212-0937 has been shipped with Example Couriers. Tracking number: EXC123456789IN.",
    link: "/orders/261212-0937",
    read: false,
    createdAt: "2026-12-13T09:20:00Z",
  },
  {
    id: "n2",
    title: "Refund sent",
    body: "Your refund of ₹399 for order 261205-4821 has been sent. Your bank may take some time to show it.",
    link: "/orders/261205-4821",
    read: false,
    createdAt: "2026-12-11T06:00:00Z",
  },
  {
    id: "n3",
    title: "Order delivered",
    body: "Your order 261205-4821 has been delivered. Thank you for shopping with us.",
    link: "/orders/261205-4821",
    read: true,
    createdAt: "2026-12-09T08:00:00Z",
  },
];
