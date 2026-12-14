"use client";

import { useId, useState } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { mainButton, outlineButton } from "@/features/ui/button";
import { Loading, Spinner } from "@/features/ui/Spinner";
import { Switch } from "@/features/ui/Switch";
import { dropDraft, keepDraft } from "./draft";
import { fromInput, GROUPS, limitText, reasonText, toInput, type Field } from "./settings";
import { useSaveSettings, useSettings, type Setting } from "./useSettings";

const input = "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none aria-[invalid=true]:border-problem";

function SettingField({ field, setting, value, error, onChange }: {
  field: Field; setting: Setting; value: string; error?: string; onChange: (value: string) => void;
}) {
  const id = useId();
  const limits = setting.type === "NUMBER" ? limitText(setting.key, setting.min, setting.max) : null;
  const notes = [field.hint, limits].filter(Boolean).join(". ");
  const described = { "aria-invalid": !!error, "aria-describedby": notes || error ? `${id}-notes` : undefined };

  let control: React.ReactNode;
  if (setting.type === "BOOLEAN") {
    control = <Switch checked={value === "true"} onChange={(on) => onChange(String(on))}>{field.label}</Switch>;
  } else if (setting.type === "LIST") {
    const chosen = value.split(",").filter(Boolean);
    control = (
      <fieldset>
        <legend className="mb-1 text-sm font-medium">{field.label}</legend>
        <div className="flex flex-wrap gap-x-6">
          {setting.allowed.map((option) => (
            <label key={option} className="flex min-h-11 items-center gap-2">
              <input type="checkbox" className="size-5 accent-[var(--brand)]" checked={chosen.includes(option)}
                onChange={(e) => onChange(setting.allowed.filter((o) => (o === option ? e.target.checked : chosen.includes(o))).join(","))} />
              {reasonText(option)}
            </label>
          ))}
        </div>
      </fieldset>
    );
  } else {
    control = (
      <>
        <label htmlFor={id} className="mb-1 block text-sm font-medium">{field.label}</label>
        {field.long ? (
          <textarea id={id} rows={5} maxLength={setting.max ?? undefined} className={`${input} py-2`} value={value} onChange={(e) => onChange(e.target.value)} {...described} />
        ) : setting.type === "TEXT" ? (
          <input id={id} maxLength={setting.max ?? undefined} className={input} value={value} onChange={(e) => onChange(e.target.value)} {...described} />
        ) : (
          <span className="flex items-center gap-2">
            {field.unit === "₹" && <span aria-hidden="true">₹</span>}
            <input id={id} inputMode="decimal" maxLength={12} className={`${input} max-w-40`} value={value} onChange={(e) => onChange(e.target.value)} {...described} />
            {field.unit && field.unit !== "₹" && <span className="text-muted">{field.unit}</span>}
          </span>
        )}
      </>
    );
  }
  return (
    <div>
      {control}
      <div id={`${id}-notes`}>
        {notes && <p className="mt-1 text-sm text-muted">{notes}</p>}
        {error && <p className="mt-1 text-sm text-problem">{error}</p>}
      </div>
    </div>
  );
}

export function SettingsForm({ restored }: { restored?: Record<string, string> }) {
  const { data: settings, isPending } = useSettings();
  const save = useSaveSettings();
  const [edited, setEdited] = useState<Record<string, string>>(restored ?? {});
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<{ good: boolean; text: string } | null>(
    restored ? { good: false, text: "You logged in again. Your changes are still here; please save them now." } : null,
  );

  if (isPending) return <Loading>Loading the settings…</Loading>;
  if (!settings) return <p className="text-problem">Could not load the settings. Please reload.</p>;

  const byKey = new Map(settings.map((s) => [s.key, s]));
  const shown = (s: Setting) => edited[s.key] ?? toInput(s.key, s.value);
  const changed = settings.filter((s) => edited[s.key] !== undefined && fromInput(s.key, edited[s.key]) !== s.value);

  const submit = async () => {
    const values: Record<string, string> = {};
    const problems: Record<string, string> = {};
    for (const s of changed) {
      const value = fromInput(s.key, edited[s.key]);
      if (value === null) problems[s.key] = "Enter an amount, such as 49 or 49.50";
      else values[s.key] = value;
    }
    setErrors(problems);
    if (Object.keys(problems).length) {
      setMessage({ good: false, text: "Please correct the marked fields." });
      return;
    }
    setMessage(null);
    keepDraft({ tab: "settings", values: edited });
    try {
      await save.mutateAsync(values);
      dropDraft();
      setEdited({});
      setMessage({ good: true, text: "Saved. The shop uses the new values from now on." });
    } catch (e) {
      const error = e instanceof ApiFailure ? e.error : undefined;
      if (error?.code === "RECENT_LOGIN_REQUIRED") {
        setMessage({ good: false, text: "Please log in again to save." }); // the browser is already on its way
        return;
      }
      dropDraft();
      if (error?.code === "VALIDATION_FAILED" && error.fieldErrors) {
        setErrors(Object.fromEntries(error.fieldErrors.map((f) => {
          const s = byKey.get(f.field);
          const limits = s?.type === "NUMBER" ? limitText(s.key, s.min, s.max) : null;
          return [f.field, limits ? `Enter a number from ${limits}` : f.message];
        })));
        setMessage({ good: false, text: "Please correct the marked fields." });
      } else {
        setMessage({ good: false, text: "Could not save. Please try again." });
      }
    }
  };

  return (
    <form noValidate className="flex max-w-3xl flex-col gap-8" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      {GROUPS.map((group) => (
        <section key={group.title} aria-label={group.title} className="flex flex-col gap-4">
          <h2 className="text-xl font-semibold">{group.title}</h2>
          {group.fields.map((field) => {
            const setting = byKey.get(field.key);
            return setting && (
              <SettingField key={field.key} field={field} setting={setting} value={shown(setting)} error={errors[field.key]}
                onChange={(value) => { setEdited((old) => ({ ...old, [field.key]: value })); setMessage(null); }} />
            );
          })}
        </section>
      ))}
      <div className="sticky bottom-0 flex flex-wrap items-center gap-3 border-t border-line bg-page py-3">
        <button type="submit" className={mainButton} disabled={save.isPending || changed.length === 0}>
          {save.isPending && <Spinner />}
          {save.isPending ? "Saving…" : changed.length > 1 ? `Save ${changed.length} changes` : "Save"}
        </button>
        {changed.length > 0 && (
          <button type="button" className={outlineButton} disabled={save.isPending} onClick={() => { setEdited({}); setErrors({}); setMessage(null); }}>
            Undo
          </button>
        )}
        <p role="status" className={`text-sm empty:hidden ${message?.good ? "text-good" : "text-problem"}`}>{message?.text}</p>
      </div>
    </form>
  );
}
