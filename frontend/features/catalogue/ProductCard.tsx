import Link from "next/link";
import type { Card } from "@/lib/types";
import { Price } from "@/features/ui/Price";
import { ProductPhoto } from "./ProductPhoto";

/** Photo 4:5 on grey, name up to 2 lines, then the price. No border. */
export function ProductCard({ card }: { card: Card }) {
  return (
    <Link href={`/products/${card.slug}`} className="group flex flex-col gap-2 rounded-[8px]">
      <ProductPhoto image={card.image} />
      <div className="flex flex-col gap-0.5 px-0.5">
        <h3 className="line-clamp-2 text-base leading-snug group-hover:text-brand">{card.name}</h3>
        <Price pricePaise={card.pricePaise} mrpPaise={card.mrpPaise} discountPercent={card.discountPercent} />
        {!card.inStock && <p className="text-sm font-medium text-problem">Sold out</p>}
      </div>
    </Link>
  );
}

/** 2 products per row on a phone, 3 on a tablet, 4 on a computer. */
export function ProductGrid({ cards }: { cards: Card[] }) {
  return (
    <ul className="grid grid-cols-2 gap-x-4 gap-y-8 md:grid-cols-3 lg:grid-cols-4">
      {cards.map((c) => (
        <li key={c.slug}>
          <ProductCard card={c} />
        </li>
      ))}
    </ul>
  );
}
