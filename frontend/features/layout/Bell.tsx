"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { BellIcon } from "@/features/ui/icons";

type Notice = { id: string; title: string; body: string; link: string; read: boolean; createdAt: string };

/**
 * Latest notifications with the unread count. Opening the list marks them all read
 * (the read-all call from session 15); the ones that were new stay highlighted while
 * the list is open.
 */
export function Bell({ notices }: { notices: Notice[] }) {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState(notices);
  const [fresh, setFresh] = useState<Set<string>>(new Set());
  const box = useRef<HTMLDivElement>(null);
  const unread = items.filter((n) => !n.read).length;

  const toggle = () => {
    if (!open) {
      setFresh(new Set(items.filter((n) => !n.read).map((n) => n.id)));
      setItems(items.map((n) => ({ ...n, read: true })));
    }
    setOpen(!open);
  };

  // Close when clicking outside or pressing Escape.
  useEffect(() => {
    if (!open) return;
    const onClick = (e: MouseEvent) => {
      if (box.current && !box.current.contains(e.target as Node)) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", onClick);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onClick);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  return (
    <div className="relative" ref={box}>
      <button
        type="button"
        onClick={toggle}
        aria-expanded={open}
        aria-label={unread ? `Notifications, ${unread} unread` : "Notifications"}
        className="relative flex size-11 items-center justify-center rounded-[8px] text-ink hover:bg-grey"
      >
        <BellIcon />
        {unread > 0 && (
          <span className="absolute top-1 right-1 min-w-5 rounded-full bg-problem px-1 text-center text-xs leading-5 font-semibold text-white">
            {unread}
          </span>
        )}
      </button>
      {open && (
        <div className="absolute right-0 z-30 mt-1 w-[min(22rem,calc(100vw-2rem))] rounded-[8px] border border-line bg-page p-2">
          <p className="px-2 py-2 font-semibold">Notifications</p>
          {items.length === 0 ? (
            <p className="px-2 pb-2 text-sm text-muted">No notifications yet.</p>
          ) : (
            <ul>
              {items.map((n) => {
                const isNew = fresh.has(n.id);
                return (
                  <li key={n.id}>
                    <Link href={n.link} onClick={() => setOpen(false)} className={`block rounded-[8px] px-2 py-2 hover:bg-grey ${isNew ? "bg-brand-light" : ""}`}>
                      <p className={`flex items-center gap-2 text-sm ${isNew ? "font-semibold" : "text-muted"}`}>
                        {n.title}
                        {isNew && <span className="rounded-full bg-brand px-1.5 text-xs font-medium text-white">New</span>}
                      </p>
                      <p className="text-sm text-muted">{n.body}</p>
                    </Link>
                  </li>
                );
              })}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
