import { Suspense } from "react";
import { CartBadge } from "@/features/cart/CartBadge";
import { AccountMenu, IfLoggedIn } from "@/features/identity/AccountMenu";
import { Bell } from "./Bell";
import { Logo } from "./Logo";
import { SearchBox } from "./SearchBox";
import { sampleNotices, sampleShop } from "@/lib/sample-data";

export function Header() {
  return (
    <header className="sticky top-0 z-20 border-b border-line bg-page">
      <div className="mx-auto flex max-w-[1200px] flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2">
        <Logo shopName={sampleShop.name} />
        <SearchBox className="order-last w-full md:order-none md:ml-4 md:w-auto md:max-w-md md:flex-1" />
        <nav aria-label="Your shop" className="ml-auto flex items-center gap-1">
          <IfLoggedIn>
            <Bell notices={sampleNotices} />
          </IfLoggedIn>
          <CartBadge />
          {/* It needs the page address, which for a product is known only when the page is asked for. */}
          <Suspense fallback={<span className="size-11" />}>
            <AccountMenu />
          </Suspense>
        </nav>
      </div>
    </header>
  );
}
