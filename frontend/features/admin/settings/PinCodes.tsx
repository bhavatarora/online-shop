"use client";

import { useId, useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { mainButton } from "@/features/ui/button";
import { SearchIcon } from "@/features/ui/icons";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { Switch } from "@/features/ui/Switch";
import { dropDraft, keepDraft } from "./draft";
import { parsePinCodes } from "./settings";
import { useServiceAreaChanges, useServiceAreas, type ServiceArea } from "./useSettings";

const input = "w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none";
const pageButton = "flex min-h-11 min-w-11 items-center justify-center rounded-[8px] px-3 text-brand hover:bg-grey disabled:text-muted";
const MAX_AT_ONCE = 1000;

const needsLogin = (e: unknown) => e instanceof ApiFailure && e.error?.code === "RECENT_LOGIN_REQUIRED";

export function PinCodes({ restored }: { restored?: { pins: string; areaName: string } }) {
  const id = useId();
  const { add, change } = useServiceAreaChanges();
  const [text, setText] = useState(restored?.pins ?? "");
  const [areaName, setAreaName] = useState(restored?.areaName ?? "");
  const [message, setMessage] = useState<{ good: boolean; text: string } | null>(
    restored?.pins ? { good: false, text: "You logged in again. Your PIN codes are still here; please add them now." } : null,
  );
  const [switchProblem, setSwitchProblem] = useState(false);
  const [typed, setTyped] = useState("");
  const [q, setQ] = useState("");
  const [page, setPage] = useState(1);
  const { data, isPending, isError, isFetching } = useServiceAreas(q, page);
  const { pinCodes, wrong } = parsePinCodes(text);

  const submit = async () => {
    if (wrong.length) {
      setMessage({ good: false, text: `Not a PIN code: ${wrong.slice(0, 10).join(", ")}${wrong.length > 10 ? ` and ${wrong.length - 10} more` : ""}` });
      return;
    }
    if (pinCodes.length === 0 || pinCodes.length > MAX_AT_ONCE) {
      setMessage({ good: false, text: pinCodes.length ? "At most 1,000 at a time." : "Enter at least one PIN code." });
      return;
    }
    setMessage(null);
    keepDraft({ tab: "pins", pins: text, areaName });
    try {
      await add.mutateAsync({ pinCodes, areaName: areaName.trim() || null });
      dropDraft();
      setText("");
      setAreaName("");
      setMessage({ good: true, text: `${pinCodes.length} PIN ${pinCodes.length === 1 ? "code is" : "codes are"} on.` });
    } catch (e) {
      if (needsLogin(e)) return;
      dropDraft();
      setMessage({ good: false, text: (e instanceof ApiFailure && e.error?.fieldErrors?.[0]?.message) || "Could not save. Please try again." });
    }
  };

  const toggle = async (area: ServiceArea, active: boolean) => {
    setSwitchProblem(false);
    keepDraft({ tab: "pins" });
    try {
      await change.mutateAsync({ ...area, active });
      dropDraft();
    } catch (e) {
      if (needsLogin(e)) return;
      dropDraft();
      setSwitchProblem(true);
    }
  };

  return (
    <div className="flex max-w-3xl flex-col gap-8">
      <form noValidate className="flex flex-col gap-3 rounded-[8px] border border-line p-4" onSubmit={(e) => { e.preventDefault(); submit(); }}>
        <h2 className="text-xl font-semibold">Add PIN codes</h2>
        <div>
          <label htmlFor={`${id}-pins`} className="mb-1 block text-sm font-medium">PIN codes</label>
          <textarea id={`${id}-pins`} rows={4} className={`${input} py-2`} value={text} aria-describedby={`${id}-hint`}
            onChange={(e) => { setText(e.target.value); setMessage(null); }} placeholder="560001, 560038, 570001" />
          <p id={`${id}-hint`} className="mt-1 text-sm text-muted">
            Type or paste up to 1,000, one per line or with commas. {pinCodes.length > 0 && `${pinCodes.length} found.`}
          </p>
        </div>
        <div>
          <label htmlFor={`${id}-area`} className="mb-1 block text-sm font-medium">Area name <span className="font-normal text-muted">(optional, for all of them)</span></label>
          <input id={`${id}-area`} maxLength={100} className={`${input} min-h-11`} value={areaName} onChange={(e) => setAreaName(e.target.value)} placeholder="For example Bengaluru" />
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <button type="submit" className={mainButton} disabled={add.isPending}>
            {add.isPending && <Spinner />}
            {add.isPending ? "Adding…" : "Add"}
          </button>
          <p role="status" className={`flex-1 text-sm empty:hidden ${message?.good ? "text-good" : "text-problem"}`}>{message?.text}</p>
        </div>
      </form>

      <section aria-label="Where the shop delivers" className="flex flex-col gap-4">
        <h2 className="text-xl font-semibold">Where the shop delivers</h2>
        <form role="search" className="flex w-full sm:w-96" onSubmit={(e) => { e.preventDefault(); setQ(typed.trim()); setPage(1); }}>
          <label htmlFor={`${id}-search`} className="sr-only">Search by PIN code or area</label>
          <input id={`${id}-search`} type="search" value={typed} onChange={(e) => setTyped(e.target.value)} placeholder="PIN code or area"
            className={`${input} min-h-11 min-w-0 rounded-r-none border-r-0`} />
          <button type="submit" aria-label="Search" className="flex min-h-11 min-w-11 items-center justify-center rounded-r-[8px] border border-line hover:border-brand hover:text-brand">
            {isFetching ? <Spinner /> : <SearchIcon className="size-5" />}
          </button>
        </form>
        {switchProblem && <p role="alert" className="text-sm text-problem">Could not save. Please try again.</p>}
        {isPending && <Loading>Loading PIN codes…</Loading>}
        {isError && <p className="text-problem">Could not load the PIN codes. Please reload.</p>}
        {data && data.items.length === 0 && (
          <p className="rounded-[8px] bg-grey px-4 py-8 text-center text-muted">
            {q ? `Nothing matches “${q}”.` : "No PIN codes yet. Until you add some, nobody can order."}
          </p>
        )}
        {data && data.items.length > 0 && (
          <div>
            <p className="mb-2 text-sm text-muted">{data.totalItems.toLocaleString("en-IN")} PIN {data.totalItems === 1 ? "code" : "codes"}</p>
            <ul className="divide-y divide-line border-y border-line">
              {data.items.map((a) => {
                const saving = change.isPending && change.variables?.pinCode === a.pinCode;
                return (
                  <li key={a.pinCode} className="flex items-center justify-between gap-3 py-1">
                    <span className="min-w-0">
                      <span className="font-medium tabular-nums">{a.pinCode}</span>
                      {a.areaName && <span className="ml-3 text-muted">{a.areaName}</span>}
                    </span>
                    <span className="flex shrink-0 items-center gap-2">
                      {saving && <Spinner className="size-5 text-brand" />}
                      <Switch checked={a.active} disabled={change.isPending} onChange={(on) => toggle(a, on)}>
                        <span className="w-8 text-sm"><span className="sr-only">Deliver to {a.pinCode}: </span>{a.active ? "On" : "Off"}</span>
                      </Switch>
                    </span>
                  </li>
                );
              })}
            </ul>
            {data.totalPages > 1 && (
              <nav aria-label="Pages" className="mt-4 flex items-center justify-center gap-2">
                <button type="button" className={pageButton} disabled={page <= 1} onClick={() => setPage(page - 1)}>Previous</button>
                <span className="text-sm text-muted">Page {data.page} of {data.totalPages}</span>
                <button type="button" className={pageButton} disabled={page >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
              </nav>
            )}
          </div>
        )}
      </section>
    </div>
  );
}
