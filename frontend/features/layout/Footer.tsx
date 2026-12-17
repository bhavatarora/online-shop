import { Suspense } from "react";
import Link from "next/link";
import { findShopInfo } from "@/lib/api/shop";

const INFO_PAGES = [
  { href: "/about", label: "About us" },
  { href: "/contact", label: "Contact" },
  { href: "/delivery", label: "Delivery" },
  { href: "/returns", label: "Returns" },
  { href: "/privacy", label: "Privacy" },
  { href: "/terms", label: "Terms" },
];

async function ShopName() {
  return (await findShopInfo())?.name;
}

async function Contact() {
  const shop = await findShopInfo();
  return (
    shop && (
      <ul className="mt-1 text-sm text-muted">
        <li className="py-1 break-words">{shop.email}</li>
        <li className="py-1">{shop.phone}</li>
        <li className="py-1 break-words">{shop.address}</li>
      </ul>
    )
  );
}

export function Footer() {
  return (
    <footer className="print:hidden mt-16 border-t border-line bg-grey">
      <div className="mx-auto grid max-w-[1200px] gap-8 px-4 py-10 sm:grid-cols-3">
        <div>
          <p className="min-h-6 font-semibold">
            <Suspense>
              <ShopName />
            </Suspense>
          </p>
          <p className="mt-1 text-sm text-muted">Clothing and everyday things, delivered across India.</p>
        </div>
        <div>
          <p className="font-semibold">Information</p>
          <ul className="mt-1 grid grid-cols-2 gap-x-4 text-sm text-muted">
            {INFO_PAGES.map((p) => (
              <li key={p.href}>
                <Link href={p.href} className="inline-flex min-h-11 items-center hover:text-brand hover:underline">
                  {p.label}
                </Link>
              </li>
            ))}
          </ul>
        </div>
        <div>
          <p className="font-semibold">Contact</p>
          <Suspense>
            <Contact />
          </Suspense>
        </div>
      </div>
      <div className="border-t border-line">
        <p className="mx-auto max-w-[1200px] px-4 py-4 text-sm text-muted">
          Test shop: payments are simulated.{" "}
          <Link href="/admin/orders" className="text-brand underline">
            Open the admin pages
          </Link>
        </p>
      </div>
    </footer>
  );
}
