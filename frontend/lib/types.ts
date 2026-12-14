/*
 * Shapes of the API answers used by the prototype pages. They are replaced by the
 * types generated from the backend's OpenAPI description as each page is connected.
 */

import type { Schemas } from "./api/client";

export type Image = { baseUrl: string; alt: string; width: number; height: number };
export type Card = Schemas["Card"];
export type Product = Schemas["Product"];

export type Cart = Schemas["Cart"];
export type CartItem = Schemas["CartItem"];
export type CartProblem = NonNullable<CartItem["problem"]>;

export type ReturnPolicy = Schemas["ReturnPolicy"];
export type OrderRow = Schemas["OrderRow"];
export type OrderStatus = OrderRow["status"];
export type PaymentMethod = OrderRow["paymentMethod"];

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

export type ShopInfo = {
  name: string;
  email: string;
  phone: string;
  address: string;
  delivery: { chargePaise: number; freeFromPaise: number };
  returnPolicy: ReturnPolicy;
  paymentMethods: PaymentMethod[];
};
