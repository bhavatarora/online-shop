"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState } from "react";
import { Logo } from "@/features/layout/Logo";
import { MenuIcon } from "@/features/ui/icons";

const MENU = [
  { href: "/admin/orders", label: "Orders", ready: true },
  { href: "/admin/products", label: "Products", ready: true },
  { href: "/admin/stock", label: "Stock", ready: false },
  { href: "/admin/customers", label: "Customers", ready: false },
  { href: "/admin/settings", label: "Settings", ready: false },
];

/** Admin layout: same colours, side menu; on a phone the menu opens from a button. */
export function AdminShell({ shopName, adminName, children }: { shopName: string; adminName: string; children: React.ReactNode }) {
  const pathname = usePathname();
  const [open, setOpen] = useState(false);

  const menu = (
    <nav aria-label="Admin" className="flex flex-col gap-1 p-3">
      {MENU.map((m) =>
        m.ready ? (
          <Link
            key={m.href}
            href={m.href}
            onClick={() => setOpen(false)}
            aria-current={pathname.startsWith(m.href) ? "page" : undefined}
            className="flex min-h-11 items-center rounded-[8px] px-3 hover:bg-page aria-[current=page]:bg-brand-light aria-[current=page]:font-semibold aria-[current=page]:text-brand"
          >
            {m.label}
          </Link>
        ) : (
          <span key={m.href} className="flex min-h-11 items-center justify-between rounded-[8px] px-3 text-muted" title="Comes in a later session">
            {m.label}
            <span className="text-xs">later</span>
          </span>
        ),
      )}
      <Link href="/" className="mt-4 flex min-h-11 items-center rounded-[8px] px-3 text-brand hover:bg-page">
        Back to the shop
      </Link>
    </nav>
  );

  return (
    <div className="flex min-h-full flex-1 flex-col">
      <header className="sticky top-0 z-20 flex items-center gap-3 border-b border-line bg-page px-4 py-2">
        <button type="button" className="flex size-11 items-center justify-center rounded-[8px] hover:bg-grey lg:hidden" aria-expanded={open} aria-controls="admin-menu" aria-label="Menu" onClick={() => setOpen(!open)}>
          <MenuIcon />
        </button>
        <Logo shopName={shopName} href="/admin/orders" />
        <span className="rounded-full bg-brand-light px-2 text-sm font-medium text-brand">Admin</span>
        <span className="ml-auto text-sm text-muted">{adminName}</span>
      </header>
      <div className="flex flex-1">
        <aside className="hidden w-56 shrink-0 border-r border-line bg-grey lg:block">{menu}</aside>
        {open && (
          <aside id="admin-menu" className="fixed inset-x-0 top-[61px] bottom-0 z-30 bg-grey lg:hidden">
            {menu}
          </aside>
        )}
        <main id="main" className="min-w-0 flex-1 px-4 py-6 lg:px-8">
          {children}
        </main>
      </div>
    </div>
  );
}
