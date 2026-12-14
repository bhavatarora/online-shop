import Link from "next/link";
import { sampleShop } from "@/lib/sample-data";

const INFO_PAGES = ["About us", "Contact", "Delivery", "Returns", "Privacy", "Terms"];

/** Information pages and contact details. The information pages come in session 16. */
export function Footer() {
  return (
    <footer className="mt-16 border-t border-line bg-grey">
      <div className="mx-auto grid max-w-[1200px] gap-8 px-4 py-10 sm:grid-cols-3">
        <div>
          <p className="font-semibold">{sampleShop.name}</p>
          <p className="mt-1 text-sm text-muted">Clothing and everyday things, delivered across India.</p>
        </div>
        <div>
          <p className="font-semibold">Information</p>
          <ul className="mt-1 grid grid-cols-2 gap-x-4 text-sm text-muted">
            {INFO_PAGES.map((p) => (
              <li key={p} className="py-1" title="Comes in session 16">
                {p}
              </li>
            ))}
          </ul>
        </div>
        <div>
          <p className="font-semibold">Contact</p>
          <ul className="mt-1 text-sm text-muted">
            <li className="py-1">{sampleShop.email}</li>
            <li className="py-1">{sampleShop.phone}</li>
            <li className="py-1">{sampleShop.address}</li>
          </ul>
        </div>
      </div>
      <div className="border-t border-line">
        <p className="mx-auto max-w-[1200px] px-4 py-4 text-sm text-muted">
          Prototype with sample data; nothing is saved.{" "}
          <Link href="/admin/orders" className="text-brand underline">
            Open the admin pages
          </Link>
        </p>
      </div>
    </footer>
  );
}
