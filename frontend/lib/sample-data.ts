/*
 * PROTOTYPE SAMPLE DATA. The only source of data for the pages not yet connected to
 * the API; nothing is saved. Each part is deleted when its page uses the real API.
 */
import type {
  AdminOrderRow,
  Attention,
  ShopInfo,
} from "./types";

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

export const sampleAdminOrders: AdminOrderRow[] = [
  { orderNumber: "261214-6120", placedAt: "2026-12-14T03:58:00Z", status: "AWAITING_CONFIRMATION", paymentMethod: "COD", totalPaise: 151900, itemCount: 1, firstItemName: "Festive gift box", source: "WEBSITE", customerName: "Priya Sharma", phone: "+919876500003", city: "Chennai", attention: ["CONFIRM_COD"] },
  { orderNumber: "261214-5512", placedAt: "2026-12-14T03:50:00Z", status: "AWAITING_PAYMENT", paymentMethod: "ONLINE", totalPaise: 116900, itemCount: 1, firstItemName: "Linen shirt for women", source: "WEBSITE", customerName: "Ravi Kumar", phone: "+919876500001", city: "Bengaluru", attention: [] },
  { orderNumber: "261213-7741", placedAt: "2026-12-13T15:20:00Z", status: "CONFIRMED", paymentMethod: "ONLINE", totalPaise: 84900, itemCount: 1, firstItemName: "Classic cotton shirt for men", source: "WEBSITE", customerName: "Anita Rao", phone: "+919876500004", city: "Bengaluru", attention: ["TO_PACK"] },
  { orderNumber: "261213-2205", placedAt: "2026-12-13T09:05:00Z", status: "CONFIRMED", paymentMethod: "COD", totalPaise: 61900, itemCount: 1, firstItemName: "Steel water bottle", source: "WHATSAPP", customerName: "Mohan Das", phone: "+919876500005", city: "Mysuru", attention: ["TO_PACK"] },
  { orderNumber: "261213-3318", placedAt: "2026-12-13T06:45:00Z", status: "PACKED", paymentMethod: "ONLINE", totalPaise: 79800, itemCount: 2, firstItemName: "Folding umbrella", source: "WEBSITE", customerName: "Kavya Nair", phone: "+919876500006", city: "Chennai", attention: ["TO_SHIP"] },
  { orderNumber: "261212-0937", placedAt: "2026-12-12T10:15:00Z", status: "SHIPPED", paymentMethod: "COD", totalPaise: 82400, itemCount: 1, firstItemName: "Cotton kurta for men", source: "WEBSITE", customerName: "Ravi Kumar", phone: "+919876500001", city: "Mysuru", attention: [] },
  { orderNumber: "261208-6604", placedAt: "2026-12-08T11:10:00Z", status: "NOT_DELIVERED", paymentMethod: "ONLINE", totalPaise: 49900, itemCount: 1, firstItemName: "Cotton T-shirt for women", source: "WEBSITE", customerName: "Farah Khan", phone: "+919876500007", city: "Bengaluru", attention: ["NOT_DELIVERED"] },
  { orderNumber: "261205-4821", placedAt: "2026-12-05T07:30:00Z", status: "DELIVERED", paymentMethod: "ONLINE", totalPaise: 124800, itemCount: 2, firstItemName: "Classic cotton shirt for men", source: "WEBSITE", customerName: "Ravi Kumar", phone: "+919876500001", city: "Bengaluru", attention: [] },
];

export const sampleAttentionCounts: Record<Attention, number> = {
  CONFIRM_COD: 1,
  TO_PACK: 2,
  TO_SHIP: 1,
  NOT_DELIVERED: 1,
  REFUND: 0,
  RETURN: 0,
  MESSAGE_FAILED: 0,
};

