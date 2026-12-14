/*
 * PROTOTYPE SAMPLE DATA (session 2). The only source of data for the clickable
 * prototype; nothing is saved. Later sessions replace each part with the real API
 * and delete it from here. Session 16 checks that this file is gone.
 *
 * Photos are drawings in public/sample (one file per photo); ProductPhoto shows a
 * baseUrl starting with "/sample/" as that file instead of the three real sizes.
 */
import type {
  Address,
  AdminOrderRow,
  Attention,
  Card,
  Cart,
  CartItem,
  Image,
  Me,
  Order,
  OrderRow,
  Product,
  ProductForm,
  ShopInfo,
} from "./types";

/** LLD section 5 price rule, for the prototype only. Session 6 uses /admin/price-preview. */
export function samplePrice(mrpPaise: number, discountPercent: number): number {
  if (discountPercent === 0) return mrpPaise;
  return Math.floor((mrpPaise * (100 - discountPercent)) / 10_000) * 100;
}

/** Sample photos are drawings in public/sample; real photos come in session 7. */
const photo = (file: string, alt: string): Image => ({
  baseUrl: `/sample/${file}`,
  alt,
  width: 800,
  height: 1000,
});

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

export const sampleMe: Me = { loggedIn: true, name: "Ravi Kumar", email: "ravi@example.com", role: "CUSTOMER" };
export const sampleAdmin: Me = { loggedIn: true, name: "Admin", email: "admin@example.com", role: "ADMIN" };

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

type SampleProduct = Product & { featured?: number; newest: number };

const p = (x: Omit<SampleProduct, "pricePaise">): SampleProduct => ({
  ...x,
  pricePaise: samplePrice(x.mrpPaise, x.discountPercent),
});

const packaging = {
  countryOfOrigin: "India",
  manufacturerDetails: "HappyBag (placeholder name and address of the manufacturer)",
};

export const sampleProducts: SampleProduct[] = [
  p({
    id: "p-shirt",
    slug: "classic-cotton-shirt-men",
    name: "Classic cotton shirt for men",
    description:
      "A soft, breathable cotton shirt with a regular fit. Easy to wash and iron, and smart enough for the office.",
    mrpPaise: 99900,
    discountPercent: 15,
    ...packaging,
    netQuantity: "1 shirt",
    sizes: [
      { id: "s-s", value: "S" },
      { id: "s-m", value: "M" },
      { id: "s-l", value: "L" },
      { id: "s-xl", value: "XL" },
    ],
    colours: [
      { id: "c-white", value: "White" },
      { id: "c-sky", value: "Sky blue" },
    ],
    variants: [
      { id: "v-shirt-s-white", sizeId: "s-s", colourId: "c-white", inStock: true },
      { id: "v-shirt-m-white", sizeId: "s-m", colourId: "c-white", inStock: true },
      { id: "v-shirt-l-white", sizeId: "s-l", colourId: "c-white", inStock: true },
      { id: "v-shirt-s-sky", sizeId: "s-s", colourId: "c-sky", inStock: true },
      { id: "v-shirt-m-sky", sizeId: "s-m", colourId: "c-sky", inStock: true },
      { id: "v-shirt-l-sky", sizeId: "s-l", colourId: "c-sky", inStock: false },
      { id: "v-shirt-xl-sky", sizeId: "s-xl", colourId: "c-sky", inStock: true },
    ],
    images: [
      { ...photo("shirt-white", "White cotton shirt, front"), colourId: "c-white" },
      { ...photo("shirt-white-back", "White cotton shirt, back"), colourId: "c-white" },
      { ...photo("shirt-sky", "Sky blue cotton shirt, front"), colourId: "c-sky" },
      { ...photo("fabric-white", "Close-up of the cotton fabric") },
    ],
    featured: 1,
    newest: 3,
  }),
  p({
    id: "p-wshirt",
    slug: "linen-shirt-women",
    name: "Linen shirt for women",
    description: "A light linen shirt with a relaxed fit, roll-up sleeves and wooden buttons.",
    mrpPaise: 129900,
    discountPercent: 10,
    ...packaging,
    netQuantity: "1 shirt",
    sizes: [
      { id: "w-xs", value: "XS" },
      { id: "w-s", value: "S" },
      { id: "w-m", value: "M" },
      { id: "w-l", value: "L" },
    ],
    colours: [
      { id: "w-beige", value: "Beige" },
      { id: "w-olive", value: "Olive" },
    ],
    variants: [
      { id: "v-w-xs-beige", sizeId: "w-xs", colourId: "w-beige", inStock: true },
      { id: "v-w-s-beige", sizeId: "w-s", colourId: "w-beige", inStock: true },
      { id: "v-w-m-beige", sizeId: "w-m", colourId: "w-beige", inStock: true },
      { id: "v-w-l-beige", sizeId: "w-l", colourId: "w-beige", inStock: true },
      { id: "v-w-s-olive", sizeId: "w-s", colourId: "w-olive", inStock: true },
      { id: "v-w-m-olive", sizeId: "w-m", colourId: "w-olive", inStock: true },
    ],
    images: [
      { ...photo("linen-beige", "Beige linen shirt"), colourId: "w-beige" },
      { ...photo("linen-olive", "Olive linen shirt"), colourId: "w-olive" },
    ],
    featured: 2,
    newest: 1,
  }),
  p({
    id: "p-bottle",
    slug: "steel-water-bottle",
    name: "Steel water bottle",
    description: "Double-wall stainless steel bottle. Keeps water cold for 24 hours and hot for 12.",
    mrpPaise: 59900,
    discountPercent: 0,
    ...packaging,
    netQuantity: "1 bottle",
    sizes: [
      { id: "b-500", value: "500 ml" },
      { id: "b-750", value: "750 ml" },
      { id: "b-1000", value: "1 litre" },
    ],
    colours: [],
    variants: [
      { id: "v-bottle-500", sizeId: "b-500", inStock: true },
      { id: "v-bottle-750", sizeId: "b-750", inStock: true },
      { id: "v-bottle-1000", sizeId: "b-1000", inStock: false },
    ],
    images: [photo("bottle-steel", "Steel water bottle")],
    featured: 3,
    newest: 5,
  }),
  p({
    id: "p-umbrella",
    slug: "folding-umbrella",
    name: "Folding umbrella",
    description: "Compact three-fold umbrella with a strong frame and a quick-dry canopy.",
    mrpPaise: 49900,
    discountPercent: 20,
    ...packaging,
    netQuantity: "1 umbrella",
    sizes: [],
    colours: [
      { id: "u-black", value: "Black" },
      { id: "u-navy", value: "Navy" },
      { id: "u-maroon", value: "Maroon" },
    ],
    variants: [
      { id: "v-umb-black", colourId: "u-black", inStock: true },
      { id: "v-umb-navy", colourId: "u-navy", inStock: false },
      { id: "v-umb-maroon", colourId: "u-maroon", inStock: true },
    ],
    images: [
      { ...photo("umbrella-black", "Black folding umbrella"), colourId: "u-black" },
      { ...photo("umbrella-navy", "Navy folding umbrella"), colourId: "u-navy" },
      { ...photo("umbrella-maroon", "Maroon folding umbrella"), colourId: "u-maroon" },
    ],
    featured: 4,
    newest: 6,
  }),
  p({
    id: "p-giftbox",
    slug: "festive-gift-box",
    name: "Festive gift box",
    description: "A ready-to-give box with a bottle, a tote bag and a handwritten card.",
    mrpPaise: 149900,
    discountPercent: 0,
    ...packaging,
    netQuantity: "1 box with 3 items",
    sizes: [],
    colours: [],
    variants: [{ id: "v-giftbox", inStock: false }],
    images: [photo("gift-box", "Festive gift box")],
    newest: 2,
  }),
  p({
    id: "p-kurta",
    slug: "cotton-kurta-men",
    name: "Cotton kurta for men",
    description: "A straight-cut cotton kurta for festivals and everyday comfort.",
    mrpPaise: 109900,
    discountPercent: 25,
    ...packaging,
    netQuantity: "1 kurta",
    sizes: [
      { id: "k-m", value: "M" },
      { id: "k-l", value: "L" },
      { id: "k-xl", value: "XL" },
    ],
    colours: [],
    variants: [
      { id: "v-kurta-m", sizeId: "k-m", inStock: true },
      { id: "v-kurta-l", sizeId: "k-l", inStock: true },
      { id: "v-kurta-xl", sizeId: "k-xl", inStock: true },
    ],
    images: [photo("kurta-cream", "Cream cotton kurta")],
    featured: 5,
    newest: 4,
  }),
  p({
    id: "p-tee",
    slug: "cotton-t-shirt-women",
    name: "Cotton T-shirt for women",
    description: "A soft round-neck T-shirt in combed cotton.",
    mrpPaise: 49900,
    discountPercent: 0,
    ...packaging,
    netQuantity: "1 T-shirt",
    sizes: [
      { id: "t-s", value: "S" },
      { id: "t-m", value: "M" },
      { id: "t-l", value: "L" },
    ],
    colours: [
      { id: "t-pink", value: "Pink" },
      { id: "t-grey", value: "Grey" },
    ],
    variants: [
      { id: "v-tee-s-pink", sizeId: "t-s", colourId: "t-pink", inStock: true },
      { id: "v-tee-m-pink", sizeId: "t-m", colourId: "t-pink", inStock: true },
      { id: "v-tee-l-pink", sizeId: "t-l", colourId: "t-pink", inStock: true },
      { id: "v-tee-m-grey", sizeId: "t-m", colourId: "t-grey", inStock: true },
    ],
    images: [
      { ...photo("tee-pink", "Pink cotton T-shirt"), colourId: "t-pink" },
      { ...photo("tee-grey", "Grey cotton T-shirt"), colourId: "t-grey" },
    ],
    newest: 7,
  }),
  p({
    id: "p-tote",
    slug: "canvas-tote-bag",
    name: "Canvas tote bag",
    description: "A sturdy canvas bag with an inside pocket, big enough for a day's shopping.",
    mrpPaise: 29900,
    discountPercent: 0,
    ...packaging,
    netQuantity: "1 bag",
    sizes: [],
    colours: [
      { id: "g-natural", value: "Natural" },
      { id: "g-black", value: "Black" },
    ],
    variants: [
      { id: "v-tote-natural", colourId: "g-natural", inStock: true },
      { id: "v-tote-black", colourId: "g-black", inStock: true },
    ],
    images: [
      { ...photo("tote-natural", "Natural canvas tote bag"), colourId: "g-natural" },
      { ...photo("tote-black", "Black canvas tote bag"), colourId: "g-black" },
    ],
    featured: 6,
    newest: 8,
  }),
];

export const toCard = (x: Product): Card => ({
  slug: x.slug,
  name: x.name,
  mrpPaise: x.mrpPaise,
  discountPercent: x.discountPercent,
  pricePaise: x.pricePaise,
  image: x.images[0] ?? null,
  inStock: x.variants.some((v) => v.inStock),
});

export const sampleHome = {
  featured: sampleProducts
    .filter((x) => x.featured)
    .sort((a, b) => a.featured! - b.featured!)
    .map(toCard),
  newest: [...sampleProducts].sort((a, b) => a.newest - b.newest).map(toCard),
};

export const findSampleProduct = (slug: string) => sampleProducts.find((x) => x.slug === slug);

/** Simplified search for the prototype; session 9 brings the real search rule. */
export function searchSampleProducts(q: string, sort: string, inStockOnly: boolean): Card[] {
  const words = q
    .toLowerCase()
    .split(/[^\p{L}\p{N}]+/u)
    .filter((w) => w && !["a", "and", "for", "in", "of", "the", "with"].includes(w));
  let found = sampleProducts.filter((x) => {
    const text = ` ${x.name.toLowerCase()} `;
    return words.every((w) => (["men", "man", "male"].includes(w) ? text.includes(` ${w}`) : text.includes(w.replace(/s$/, ""))));
  });
  if (inStockOnly) found = found.filter((x) => x.variants.some((v) => v.inStock));
  if (sort === "price_asc") found = [...found].sort((a, b) => a.pricePaise - b.pricePaise);
  else if (sort === "price_desc") found = [...found].sort((a, b) => b.pricePaise - a.pricePaise);
  else found = [...found].sort((a, b) => a.newest - b.newest);
  return found.map(toCard);
}

/* ---------- Cart ---------- */

function cartItem(slug: string, variantId: string, quantity: number, problem: CartItem["problem"] = null): CartItem {
  const x = findSampleProduct(slug)!;
  const v = x.variants.find((y) => y.id === variantId)!;
  const size = x.sizes.find((s) => s.id === v.sizeId)?.value;
  const colour = x.colours.find((c) => c.id === v.colourId)?.value;
  const image = x.images.find((i) => i.colourId && i.colourId === v.colourId) ?? x.images.find((i) => !i.colourId) ?? x.images[0];
  return {
    variantId,
    slug,
    name: x.name,
    size,
    colour,
    image: image ?? null,
    mrpPaise: x.mrpPaise,
    pricePaise: x.pricePaise,
    quantity,
    maxQuantity: problem === "OUT_OF_STOCK" ? 0 : 10,
    problem,
  };
}

export const sampleCartItems: CartItem[] = [
  cartItem("classic-cotton-shirt-men", "v-shirt-m-white", 1),
  cartItem("steel-water-bottle", "v-bottle-750", 2),
  cartItem("folding-umbrella", "v-umb-navy", 1, "OUT_OF_STOCK"),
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

/* ---------- Addresses ---------- */

export const sampleAddresses: Address[] = [
  {
    id: "a-home",
    recipientName: "Ravi Kumar",
    phone: "+919876500001",
    line1: "12, 3rd Cross, Indiranagar",
    landmark: "Near the metro station",
    city: "Bengaluru",
    state: "Karnataka",
    pinCode: "560038",
    isDefault: true,
  },
  {
    id: "a-parents",
    recipientName: "Suresh Kumar",
    phone: "+919876500002",
    line1: "45, Gandhi Nagar",
    city: "Mysuru",
    state: "Karnataka",
    pinCode: "570001",
    isDefault: false,
  },
];

/** PIN codes the prototype delivers to. */
export const sampleServedPins = ["560038", "560001", "560102", "570001", "600001"];

/* ---------- Orders ---------- */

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

/* ---------- Admin ---------- */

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

export const sampleAdminProducts = sampleProducts.map((x) => ({
  id: x.id,
  name: x.name,
  image: x.images[0] ?? null,
  pricePaise: x.pricePaise,
  status: (x.slug === "festive-gift-box" ? "DRAFT" : "PUBLISHED") as "DRAFT" | "PUBLISHED",
  updatedAt: "2026-12-12T08:00:00Z",
}));

export const emptyProductForm: ProductForm = {
  name: "",
  description: "",
  keywords: "",
  mrpPaise: 0,
  discountPercent: 0,
  sizes: [],
  colours: [],
  variants: [{ active: true }],
};

export function sampleProductForm(id: string): ProductForm | undefined {
  const x = sampleProducts.find((y) => y.id === id);
  if (!x) return undefined;
  return {
    id: x.id,
    version: 3,
    status: x.slug === "festive-gift-box" ? "DRAFT" : "PUBLISHED",
    slug: x.slug,
    name: x.name,
    description: x.description,
    keywords: x.name.toLowerCase().includes("shirt") ? "clothes, clothing, top" : "",
    mrpPaise: x.mrpPaise,
    discountPercent: x.discountPercent,
    pricePaise: x.pricePaise,
    featuredRank: x.featured,
    countryOfOrigin: x.countryOfOrigin,
    manufacturerDetails: x.manufacturerDetails,
    netQuantity: x.netQuantity,
    sizes: x.sizes,
    colours: x.colours,
    variants: [
      ...x.variants.map((v) => ({
        id: v.id,
        size: x.sizes.find((s) => s.id === v.sizeId)?.value,
        colour: x.colours.find((c) => c.id === v.colourId)?.value,
        sku: `HB-${v.id.slice(2).toUpperCase()}`,
        active: true,
      })),
      // Combinations the shop does not sell are saved variants that are switched off.
      ...x.sizes.flatMap((s) =>
        x.colours
          .filter((c) => !x.variants.some((v) => v.sizeId === s.id && v.colourId === c.id))
          .map((c) => ({ id: `v-off-${s.id}-${c.id}`, size: s.value, colour: c.value, active: false })),
      ),
    ],
  };
}
