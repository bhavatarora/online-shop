/* Short names for the generated API types that many components share. */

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
