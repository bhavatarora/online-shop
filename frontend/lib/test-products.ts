import type { Product } from "./types";

/* Products for the unit tests. */

const photo = (alt: string, colourId: string | null = null) => ({ baseUrl: "/api/v1/media/x", alt, width: 800, height: 1000, colourId });
const base = { description: "Good", mrpPaise: 99900, discountPercent: 15, pricePaise: 84900 };

export const shirt: Product = {
  ...base,
  id: "p-shirt",
  slug: "shirt",
  name: "Shirt",
  sizes: [{ id: "s-s", value: "S" }, { id: "s-m", value: "M" }, { id: "s-l", value: "L" }, { id: "s-xl", value: "XL" }],
  colours: [{ id: "c-white", value: "White" }, { id: "c-sky", value: "Sky blue" }],
  variants: [
    { id: "v-shirt-s-white", sizeId: "s-s", colourId: "c-white", inStock: true, maxQuantity: 10 },
    { id: "v-shirt-m-white", sizeId: "s-m", colourId: "c-white", inStock: true, maxQuantity: 10 },
    { id: "v-shirt-l-white", sizeId: "s-l", colourId: "c-white", inStock: true, maxQuantity: 10 },
    { id: "v-shirt-s-sky", sizeId: "s-s", colourId: "c-sky", inStock: true, maxQuantity: 10 },
    { id: "v-shirt-m-sky", sizeId: "s-m", colourId: "c-sky", inStock: true, maxQuantity: 10 },
    { id: "v-shirt-l-sky", sizeId: "s-l", colourId: "c-sky", inStock: false, maxQuantity: 0 },
    { id: "v-shirt-xl-sky", sizeId: "s-xl", colourId: "c-sky", inStock: true, maxQuantity: 2 },
  ],
  images: [photo("White cotton shirt, front", "c-white"), photo("Sky blue cotton shirt, front", "c-sky"), photo("Close-up of the cotton fabric")],
};

/* The API sends null for a size or colour that a product does not have. */
export const bottle: Product = {
  ...base,
  id: "p-bottle",
  slug: "bottle",
  name: "Bottle",
  sizes: [{ id: "b-500", value: "500 ml" }, { id: "b-1000", value: "1 litre" }],
  colours: [],
  variants: [
    { id: "v-bottle-500", sizeId: "b-500", colourId: null, inStock: true, maxQuantity: 10 },
    { id: "v-bottle-1000", sizeId: "b-1000", colourId: null, inStock: false, maxQuantity: 0 },
  ],
  images: [photo("Bottle")],
};

export const giftBox: Product = {
  ...base,
  id: "p-giftbox",
  slug: "gift-box",
  name: "Gift box",
  sizes: [],
  colours: [],
  variants: [{ id: "v-giftbox", sizeId: null, colourId: null, inStock: false, maxQuantity: 0 }],
  images: [],
};
