import Link from "next/link";
import { UserIcon } from "@/features/ui/icons";
import { CartBadge } from "@/features/cart/CartBadge";
import { Bell } from "./Bell";
import { Logo } from "./Logo";
import { SearchBox } from "./SearchBox";
import { sampleMe, sampleNotices, sampleShop } from "@/lib/sample-data";

/** Shop name, search, bell (logged in), cart count, account. */
export function Header() {
  const me = sampleMe;
  return (
    <header className="sticky top-0 z-20 border-b border-line bg-page">
      <div className="mx-auto flex max-w-[1200px] flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2">
        <Logo shopName={sampleShop.name} />
        <SearchBox className="order-last w-full md:order-none md:ml-4 md:w-auto md:max-w-md md:flex-1" />
        <nav aria-label="Your shop" className="ml-auto flex items-center gap-1">
          {me.loggedIn && <Bell notices={sampleNotices} />}
          <CartBadge />
          {me.loggedIn ? (
            <Link href="/orders" className="flex min-h-11 items-center gap-1 rounded-[8px] px-2 hover:bg-grey">
              <UserIcon />
              <span className="hidden text-sm sm:inline">{me.name.split(" ")[0]}</span>
              <span className="sr-only">, my orders</span>
            </Link>
          ) : (
            <Link href="/login" className="flex min-h-11 items-center px-2 text-brand">
              Log in
            </Link>
          )}
        </nav>
      </div>
    </header>
  );
}
