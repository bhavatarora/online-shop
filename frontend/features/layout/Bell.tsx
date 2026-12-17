"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { BellIcon } from "@/features/ui/icons";
import { Spinner } from "@/features/ui/Spinner";
import { formatDateTime } from "@/lib/format";
import { useLiveUpdates, useNotices, useReadAll, type Audience } from "@/features/notifications/useNotices";

const pageButton = "min-h-11 rounded-[8px] px-3 text-sm text-brand hover:bg-grey disabled:text-muted disabled:hover:bg-transparent";

/**
 * Opening the list marks all notices read; the ones that were new stay highlighted while the list is open. The list
 * loads again whenever the backend says something changed.
 */
export function Bell({ audience }: { audience: Audience }) {
  const [open, setOpen] = useState(false);
  const [page, setPage] = useState(1);
  const [fresh, setFresh] = useState<Set<string>>(new Set());
  const box = useRef<HTMLDivElement>(null);
  const { data, isPending, isError } = useNotices(audience, page);
  const readAll = useReadAll(audience);
  useLiveUpdates(audience);
  const unread = data?.unreadCount ?? 0;

  const toggle = () => {
    if (!open) {
      setPage(1);
      setFresh(new Set((data?.items ?? []).filter((n) => !n.read).map((n) => n.id)));
      if (unread > 0) readAll.mutate();
    }
    setOpen(!open);
  };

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

  // While the list is open, notices arriving now are new too.
  const isNew = (n: { id: string; read: boolean }) => fresh.has(n.id) || !n.read;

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
            {unread > 99 ? "99+" : unread}
          </span>
        )}
      </button>
      {open && (
        <div className="absolute right-0 z-30 mt-1 w-[min(22rem,calc(100vw-2rem))] rounded-[8px] border border-line bg-page p-2">
          <p className="px-2 py-2 font-semibold">{audience === "admin" ? "Shop notifications" : "Notifications"}</p>
          {isPending ? (
            <p className="flex items-center gap-2 px-2 pb-2 text-sm text-muted"><Spinner /> Loading…</p>
          ) : isError ? (
            <p className="px-2 pb-2 text-sm text-problem">Could not load the notifications.</p>
          ) : data.items.length === 0 ? (
            <p className="px-2 pb-2 text-sm text-muted">No notifications yet.</p>
          ) : (
            <>
              <ul className="max-h-[60vh] overflow-y-auto">
                {data.items.map((n) => {
                  const highlight = isNew(n);
                  return (
                    <li key={n.id}>
                      <Link href={n.link} onClick={() => setOpen(false)}
                        className={`block rounded-[8px] px-2 py-2 hover:bg-grey ${highlight ? "bg-brand-light" : ""}`}>
                        <p className={`flex items-center gap-2 text-sm ${highlight ? "font-semibold" : "text-muted"}`}>
                          {n.title}
                          {highlight && <span className="rounded-full bg-brand px-1.5 text-xs font-medium text-white">New</span>}
                        </p>
                        <p className="text-sm text-muted">{n.body}</p>
                        <p className="text-xs text-muted">{formatDateTime(n.createdAt)}</p>
                      </Link>
                    </li>
                  );
                })}
              </ul>
              {data.totalPages > 1 && (
                <nav aria-label="Notification pages" className="flex items-center justify-between border-t border-line pt-1">
                  <button type="button" className={pageButton} disabled={page <= 1} onClick={() => setPage(page - 1)}>
                    Newer
                  </button>
                  <span className="text-xs text-muted">Page {data.page} of {data.totalPages}</span>
                  <button type="button" className={pageButton} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>
                    Older
                  </button>
                </nav>
              )}
            </>
          )}
        </div>
      )}
    </div>
  );
}
