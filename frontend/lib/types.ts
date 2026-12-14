/*
 * Shapes of the API answers from LLD section 8. Session 3 replaces these with
 * the types generated from the backend's OpenAPI description.
 */

export type Image = { baseUrl: string; alt: string; width: number; height: number };
export type Option = { id: string; value: string };

export type Card = {
  slug: string;
  name: string;
  mrpPaise: number;
  discountPercent: number;
  pricePaise: number;
  image: Image | null;
  inStock: boolean;
};

export type Variant = { id: string; sizeId?: string; colourId?: string; inStock: boolean };

export type Product = Omit<Card, "image" | "inStock"> & {
  id: string;
  description: string;
  countryOfOrigin?: string;
  manufacturerDetails?: string;
  netQuantity?: string;
  sizes: Option[];
  colours: Option[];
  variants: Variant[];
  images: (Image & { colourId?: string })[];
};

export type IndianState = string;

export type Address = {
  id: string;
  recipientName: string;
  phone: string;
  line1: string;
  line2?: string;
  landmark?: string;
  city: string;
  state: IndianState;
  pinCode: string;
  isDefault: boolean;
};

export type CartProblem = "NOT_SOLD" | "OUT_OF_STOCK" | "NOT_ENOUGH";

export type CartItem = {
  variantId: string;
  slug: string;
  name: string;
  size?: string;
  colour?: string;
  image: Image | null;
  mrpPaise: number;
  pricePaise: number;
  quantity: number;
  maxQuantity: number;
  problem: CartProblem | null;
};

export type Cart = { items: CartItem[]; itemsTotalPaise: number; canCheckout: boolean };

export type ReturnReason = "DEFECTIVE" | "DAMAGED" | "WRONG_ITEM";
export type ReturnPolicy = { accepted: boolean; days: number; reasons: ReturnReason[]; text: string };

export type PaymentMethod = "ONLINE" | "COD" | "DIRECT";

export type OrderStatus =
  | "AWAITING_PAYMENT"
  | "AWAITING_CONFIRMATION"
  | "CONFIRMED"
  | "PACKED"
  | "SHIPPED"
  | "DELIVERED"
  | "NOT_DELIVERED"
  | "CANCELLED";

export type OrderRow = {
  orderNumber: string;
  placedAt: string;
  status: OrderStatus;
  paymentMethod: PaymentMethod;
  totalPaise: number;
  itemCount: number;
  firstItemName: string;
};

export type Order = OrderRow & {
  items: {
    id: string;
    variantId: string;
    name: string;
    size?: string;
    colour?: string;
    mrpPaise: number;
    unitPricePaise: number;
    quantity: number;
  }[];
  itemsTotalPaise: number;
  discountPaise: number;
  deliveryChargePaise: number;
  address: Omit<Address, "id" | "isDefault">;
  paymentStatus: string;
  expiresAt?: string;
  cancelReason?: string;
  deliveredOn?: string;
  shipment?: { status: string; courierName: string; trackingNumber: string; trackingUrl?: string };
  refunds: { amountPaise: number; reason: string; status: string; sentAt?: string }[];
  returns: { status: string; reason: ReturnReason; reportedOn: string; rejectionReason?: string }[];
  returnPolicy: ReturnPolicy;
  timeline: { status: OrderStatus; at: string }[];
  allowedActions: ("cancel" | "pay")[];
};

export type Attention =
  | "CONFIRM_COD"
  | "TO_PACK"
  | "TO_SHIP"
  | "NOT_DELIVERED"
  | "REFUND"
  | "RETURN"
  | "MESSAGE_FAILED";

export type AdminOrderRow = OrderRow & {
  source: "WEBSITE" | "WHATSAPP" | "PHONE" | "OTHER";
  customerName: string;
  phone: string;
  city: string;
  attention: Attention[];
};

export type ProductForm = {
  id?: string;
  version?: number;
  status?: "DRAFT" | "PUBLISHED" | "ARCHIVED";
  slug?: string;
  name: string;
  description: string;
  keywords: string;
  mrpPaise: number;
  discountPercent: number;
  pricePaise?: number;
  featuredRank?: number;
  countryOfOrigin?: string;
  manufacturerDetails?: string;
  netQuantity?: string;
  sizes: { id?: string; value: string }[];
  colours: { id?: string; value: string }[];
  variants: { id?: string; size?: string; colour?: string; sku?: string; active: boolean }[];
};

export type ShopInfo = {
  name: string;
  email: string;
  phone: string;
  address: string;
  delivery: { chargePaise: number; freeFromPaise: number };
  returnPolicy: ReturnPolicy;
  paymentMethods: PaymentMethod[];
};

export type Me = { loggedIn: false } | { loggedIn: true; name: string; email: string; role: "CUSTOMER" | "ADMIN" };
