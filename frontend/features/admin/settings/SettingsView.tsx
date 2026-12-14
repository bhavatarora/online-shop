"use client";

import { useEffect, useState } from "react";
import { Loading } from "@/features/ui/Spinner";
import { formatDateTime } from "@/lib/format";
import { dropDraft, readDraft, type Tab } from "./draft";
import { PinCodes } from "./PinCodes";
import { changeLabel, changeValue } from "./settings";
import { SettingsForm } from "./SettingsForm";
import { useChanges } from "./useSettings";

const TABS: { value: Tab; label: string }[] = [
  { value: "settings", label: "Settings" },
  { value: "pins", label: "PIN codes" },
  { value: "history", label: "Change history" },
];
const pageButton = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3 text-brand hover:bg-grey disabled:text-muted";

function History() {
  const [page, setPage] = useState(1);
  const { data, isPending, isError } = useChanges(page);
  if (isPending) return <Loading>Loading the changes…</Loading>;
  if (isError) return <p className="text-problem">Could not load the changes. Please reload.</p>;
  if (data.items.length === 0) return <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">Nothing has been changed yet.</p>;
  return (
    <div className="max-w-3xl">
      <ul className="divide-y divide-line border-y border-line">
        {data.items.map((c, i) => (
          <li key={`${c.at}-${c.key}-${i}`} className="py-3">
            <p className="font-medium">{changeLabel(c.key)}</p>
            <p className="line-clamp-4 break-words">
              <span className="text-muted">{changeValue(c.key, c.oldValue)}</span>
              <span aria-label="changed to"> → </span>
              {changeValue(c.key, c.newValue)}
            </p>
            <p className="text-sm text-muted">{formatDateTime(c.at)} · {c.actorName}</p>
          </li>
        ))}
      </ul>
      {data.totalPages > 1 && (
        <nav aria-label="Pages" className="mt-4 flex items-center justify-center gap-2">
          <button type="button" className={pageButton} disabled={page <= 1} onClick={() => setPage(page - 1)}>Newer</button>
          <span className="text-sm text-muted">Page {data.page} of {data.totalPages}</span>
          <button type="button" className={pageButton} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>Older</button>
        </nav>
      )}
    </div>
  );
}

export function SettingsView() {
  const [draft] = useState(readDraft);
  const [tab, setTab] = useState<Tab>(draft?.tab ?? "settings");
  const [restore, setRestore] = useState(true);

  useEffect(dropDraft, []);

  return (
    <div className="flex flex-col gap-6">
      <h1 className="text-[28px] font-semibold">Settings</h1>
      <div role="group" aria-label="Part of the settings" className="flex flex-wrap gap-2">
        {TABS.map((t) => (
          <button key={t.value} type="button" aria-pressed={tab === t.value} onClick={() => { setTab(t.value); setRestore(false); }}
            className="min-h-11 rounded-[8px] border border-line px-4 hover:border-brand aria-pressed:border-brand aria-pressed:bg-brand-light aria-pressed:font-semibold aria-pressed:text-brand">
            {t.label}
          </button>
        ))}
      </div>
      {tab === "settings" && <SettingsForm restored={restore ? draft?.values : undefined} />}
      {tab === "pins" && <PinCodes restored={restore && draft?.pins ? { pins: draft.pins, areaName: draft.areaName ?? "" } : undefined} />}
      {tab === "history" && <History />}
    </div>
  );
}
