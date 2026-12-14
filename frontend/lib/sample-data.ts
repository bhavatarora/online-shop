/*
 * PROTOTYPE SAMPLE DATA. The only source of data for the pages not yet connected to
 * the API; nothing is saved. Each part is deleted when its page uses the real API.
 */
import type {
  Address,
  AdminOrderRow,
  Attention,
  Cart,
  CartItem,
  Order,
  OrderRow,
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

export function buildCart(items: CartItem[]): Cart {
  return {
    items,
    itemsTotalPaise: items.reduce((t, i) => t + i.pricePaise * i.quantity, 0),
    canCheckout: items.length > 0 && items.every((i) => i.problem === null),
  };
}

export const deliveryChargeFor = (itemsTotalPaise: number) =>
  itemsTotalPaise >= sampleShop.delivery.freeFromPaise ? 0 : sampleShop.delivery.chargePaise;

export const sampleCodLimitPaise = 500000;

export const sampleAddresses: Address[] = [
  {
    id: "a-home",
    recipientName: "Ravi Kumar",
    phone: "+919876500001",
    line1: "12, 3rd Cross, Indiranagar",
    landmark: "Near the metro station",
    city: "Bengaluru",
    state: "KARNATAKA",
    pinCode: "560038",
    isDefault: true,
  },
  {
    id: "a-parents",
    recipientName: "Suresh Kumar",
    phone: "+919876500002",
    line1: "45, Gandhi Nagar",
    city: "Mysuru",
    state: "KARNATAKA",
    pinCode: "570001",
    isDefault: false,
  },
];

export const sampleServedPins = ["560038", "560001", "560102", "570001", "600001"];

const addressOf = ({ recipientName, phone, line1, line2, landmark, city, state, pinCode }: Address) => ({
  recipientName,
  phone,
  line1,
  line2,
  landmark,
  city,
  state,
  pinCode,
});

export const sampleOrders: Order[] = [
  {
    orderNumber: "261214-5512",
    placedAt: "2026-12-14T03:50:00Z",
    status: "AWAITING_PAYMENT",
    paymentMethod: "ONLINE",
    totalPaise: 106910,
    itemCount: 1,
    firstItemName: "Linen shirt for women",
    items: [
      { id: "i1", variantId: "v-w-m-beige", name: "Linen shirt for women", size: "M", colour: "Beige", mrpPaise: 129900, unitPricePaise: 116900, quantity: 1 },
    ],
    itemsTotalPaise: 116900,
    discountPaise: 0,
    deliveryChargePaise: 0,
    address: addressOf(sampleAddresses[0]),
    paymentStatus: "NOT_COMPLETED",
    expiresAt: "2026-12-14T04:05:00Z",
    refunds: [],
    returns: [],
    returnPolicy: sampleShop.returnPolicy,
    timeline: [{ status: "AWAITING_PAYMENT", at: "2026-12-14T03:50:00Z" }],
    allowedActions: ["cancel", "pay"],
  },
  {
    orderNumber: "261212-0937",
    placedAt: "2026-12-12T10:15:00Z",
    status: "SHIPPED",
    paymentMethod: "COD",
    totalPaise: 81800,
    itemCount: 2,
    firstItemName: "Cotton kurta for men",
    items: [
      { id: "i2", variantId: "v-kurta-l", name: "Cotton kurta for men", size: "L", mrpPaise: 109900, unitPricePaise: 82400, quantity: 1 },
    ],
    itemsTotalPaise: 82400,
    discountPaise: 0,
    deliveryChargePaise: 0,
    address: addressOf(sampleAddresses[1]),
    paymentStatus: "PENDING",
    shipment: {
      status: "PICKED_UP",
      courierName: "Example Couriers",
      trackingNumber: "EXC123456789IN",
      trackingUrl: "https://tracking.example.com/EXC123456789IN",
    },
    refunds: [],
    returns: [],
    returnPolicy: sampleShop.returnPolicy,
    timeline: [
      { status: "AWAITING_CONFIRMATION", at: "2026-12-12T10:15:00Z" },
      { status: "CONFIRMED", at: "2026-12-12T11:02:00Z" },
      { status: "PACKED", at: "2026-12-13T05:40:00Z" },
      { status: "SHIPPED", at: "2026-12-13T09:20:00Z" },
    ],
    allowedActions: [],
  },
  {
    orderNumber: "261205-4821",
    placedAt: "2026-12-05T07:30:00Z",
    status: "DELIVERED",
    paymentMethod: "ONLINE",
    totalPaise: 128700,
    itemCount: 3,
    firstItemName: "Classic cotton shirt for men",
    items: [
      { id: "i3", variantId: "v-shirt-m-white", name: "Classic cotton shirt for men", size: "M", colour: "White", mrpPaise: 99900, unitPricePaise: 84900, quantity: 1 },
      { id: "i4", variantId: "v-umb-black", name: "Folding umbrella", colour: "Black", mrpPaise: 49900, unitPricePaise: 39900, quantity: 1 },
    ],
    itemsTotalPaise: 124800,
    discountPaise: 0,
    deliveryChargePaise: 0,
    address: addressOf(sampleAddresses[0]),
    paymentStatus: "PAID",
    deliveredOn: "2026-12-09",
    shipment: { status: "DELIVERED", courierName: "Example Couriers", trackingNumber: "EXC987654321IN" },
    refunds: [{ amountPaise: 39900, reason: "RETURN", status: "SENT", sentAt: "2026-12-11T06:00:00Z" }],
    returns: [{ status: "ACCEPTED", reason: "DEFECTIVE", reportedOn: "2026-12-10" }],
    returnPolicy: sampleShop.returnPolicy,
    timeline: [
      { status: "AWAITING_PAYMENT", at: "2026-12-05T07:30:00Z" },
      { status: "CONFIRMED", at: "2026-12-05T07:31:00Z" },
      { status: "PACKED", at: "2026-12-06T05:00:00Z" },
      { status: "SHIPPED", at: "2026-12-06T10:00:00Z" },
      { status: "DELIVERED", at: "2026-12-09T08:00:00Z" },
    ],
    allowedActions: [],
  },
  {
    orderNumber: "261128-1180",
    placedAt: "2026-11-28T12:00:00Z",
    status: "CANCELLED",
    paymentMethod: "COD",
    totalPaise: 31900,
    itemCount: 1,
    firstItemName: "Canvas tote bag",
    items: [
      { id: "i5", variantId: "v-tote-natural", name: "Canvas tote bag", colour: "Natural", mrpPaise: 29900, unitPricePaise: 29900, quantity: 1 },
    ],
    itemsTotalPaise: 29900,
    discountPaise: 0,
    deliveryChargePaise: 2000,
    address: addressOf(sampleAddresses[0]),
    paymentStatus: "NOT_COLLECTED",
    cancelReason: "BY_CUSTOMER",
    refunds: [],
    returns: [],
    returnPolicy: sampleShop.returnPolicy,
    timeline: [
      { status: "AWAITING_CONFIRMATION", at: "2026-11-28T12:00:00Z" },
      { status: "CANCELLED", at: "2026-11-28T14:30:00Z" },
    ],
    allowedActions: [],
  },
];

// Keep each sample order's totals consistent with its items.
for (const o of sampleOrders) {
  o.itemsTotalPaise = o.items.reduce((t, i) => t + i.unitPricePaise * i.quantity, 0);
  o.itemCount = o.items.reduce((t, i) => t + i.quantity, 0);
  o.totalPaise = o.itemsTotalPaise - o.discountPaise + o.deliveryChargePaise;
}

export const sampleOrderRows: OrderRow[] = sampleOrders.map(
  ({ orderNumber, placedAt, status, paymentMethod, totalPaise, itemCount, firstItemName }) => ({
    orderNumber,
    placedAt,
    status,
    paymentMethod,
    totalPaise,
    itemCount,
    firstItemName,
  }),
);

export const findSampleOrder = (n: string) => sampleOrders.find((o) => o.orderNumber === n);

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

