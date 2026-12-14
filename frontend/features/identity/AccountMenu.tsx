"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { UserIcon } from "@/features/ui/icons";
import { useInBrowser } from "@/features/ui/useInBrowser";
import { loginUrl } from "@/lib/api/client";
import { useLogout, useMe } from "./useMe";
import { Spinner } from "@/features/ui/Spinner";

export function AccountMenu() {
  const { data: me, isPending } = useMe();
  const inBrowser = useInBrowser();
  const logout = useLogout();
  const pathname = usePathname();
  const inAdmin = pathname.startsWith("/admin");
  const [open, setOpen] = useState(false);
  const box = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onClick = (e: MouseEvent) => box.current && !box.current.contains(e.target as Node) && setOpen(false);
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", onClick);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onClick);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  if (!inBrowser || isPending) {
    return <span className="flex size-11 items-center justify-center text-muted" role="status" aria-label="Checking login"><Spinner /></span>;
  }
  if (!me?.loggedIn) {
    return (
      <Link href={loginUrl(pathname === "/login" ? "/" : pathname)} className="flex min-h-11 items-center rounded-[8px] px-3 font-medium text-brand hover:bg-grey">
        Log in
      </Link>
    );
  }

  const firstName = (me.name ?? me.email ?? "Account").split(" ")[0];
  const item = "flex min-h-11 w-full items-center gap-2 rounded-[8px] px-3 text-left hover:bg-grey disabled:opacity-60";
  return (
    <div className="relative" ref={box}>
      <button
        type="button"
        onClick={() => setOpen(!open)}
        aria-expanded={open}
        aria-haspopup="menu"
        className="flex min-h-11 items-center gap-1 rounded-[8px] px-2 hover:bg-grey"
      >
        <UserIcon />
        <span className={`max-w-28 truncate text-sm ${inAdmin ? "max-sm:sr-only" : ""}`}>{firstName}</span>
      </button>
      {open && (
        <div role="menu" className="absolute right-0 z-30 mt-1 w-64 rounded-[8px] border border-line bg-page p-2">
          <div className="px-3 py-2">
            <p className="font-semibold">{me.name}</p>
            <p className="truncate text-sm text-muted">{me.email}</p>
          </div>
          {me.role === "ADMIN" && !inAdmin && (
            <Link role="menuitem" href="/admin/orders" className={item} onClick={() => setOpen(false)}>
              Admin pages
            </Link>
          )}
          <Link role="menuitem" href="/account" className={item} onClick={() => setOpen(false)}>
            My account
          </Link>
          <Link role="menuitem" href="/orders" className={item} onClick={() => setOpen(false)}>
            My orders
          </Link>
          <button role="menuitem" type="button" className={item} disabled={logout.isPending} onClick={() => logout.mutate(false)}>
            {logout.isPending && !logout.variables && <Spinner />}
            Log out
          </button>
          <button
            role="menuitem"
            type="button"
            className={`${item} text-problem`}
            disabled={logout.isPending}
            onClick={() => logout.mutate(true)}
          >
            {logout.isPending && logout.variables && <Spinner />}
            Log out of all devices
          </button>
          {logout.isError && (
            <p role="alert" className="px-3 py-1 text-sm text-problem">
              Logout did not work. Please try again.
            </p>
          )}
        </div>
      )}
    </div>
  );
}

export function IfLoggedIn({ children }: { children: React.ReactNode }) {
  const { data: me } = useMe();
  return me?.loggedIn ? <>{children}</> : null;
}
