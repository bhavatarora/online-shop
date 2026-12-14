"use client";

import { useId, useState } from "react";
import { addressErrors, type AddressInput } from "@/lib/address-rules";
import { INDIAN_STATES } from "@/lib/indian-states";
import { mainButton, outlineButton } from "@/features/ui/button";
import { Spinner } from "@/features/ui/Spinner";

export type AddressValues = AddressInput & { isDefault: boolean };

export const EMPTY_ADDRESS: AddressValues = {
  recipientName: "",
  phone: "",
  line1: "",
  line2: "",
  landmark: "",
  city: "",
  state: "",
  pinCode: "",
  isDefault: false,
};

type FieldError = { field: string; message: string };

const FIELDS: {
  key: keyof AddressInput;
  label: string;
  max: number;
  optional?: boolean;
  inputMode?: "numeric" | "tel";
  autoComplete?: string;
  wide?: boolean;
}[] = [
  { key: "recipientName", label: "Full name", max: 100, autoComplete: "name" },
  { key: "phone", label: "Mobile number", max: 15, inputMode: "tel", autoComplete: "tel" },
  { key: "line1", label: "House number and street", max: 150, autoComplete: "address-line1", wide: true },
  { key: "line2", label: "Area", max: 150, optional: true, autoComplete: "address-line2", wide: true },
  { key: "landmark", label: "Landmark", max: 100, optional: true },
  { key: "city", label: "City or town", max: 80, autoComplete: "address-level2" },
  { key: "pinCode", label: "PIN code", max: 6, inputMode: "numeric", autoComplete: "postal-code" },
];

const input =
  "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none aria-[invalid=true]:border-problem";

/**
 * Checked in the browser first so mistakes show at once; the backend checks again and its field errors are shown next
 * to the fields.
 */
export function AddressForm({
  title,
  formId,
  initial = EMPTY_ADDRESS,
  submitLabel,
  showDefaultOption = false,
  onSave,
  onCancel,
}: {
  title: string;
  /** For a button outside the form that submits it. */
  formId?: string;
  initial?: AddressValues;
  submitLabel: string;
  showDefaultOption?: boolean;
  onSave: (value: AddressValues) => Promise<FieldError[] | void>;
  onCancel?: () => void;
}) {
  const id = useId();
  const [value, setValue] = useState(initial);
  const [shown, setShown] = useState(false);
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const errors: Record<string, string | undefined> = { ...(shown ? addressErrors(value) : {}), ...serverErrors };

  const change = (key: keyof AddressValues, v: string | boolean) => {
    setValue((before) => ({ ...before, [key]: v }));
    setServerErrors((e) => ({ ...e, [key]: "" }));
  };

  return (
    <form
      id={formId}
      noValidate
      className="grid gap-3 rounded-[8px] border border-line p-4 sm:grid-cols-2"
      onSubmit={async (e) => {
        e.preventDefault();
        if (saving) return; // a button outside the form may still be enabled
        const fields = Array.from(e.currentTarget.elements) as HTMLElement[];
        // The button can be far from the field with the mistake, above all on a phone.
        const goToFirst = (wrong: string[]) => fields.find((f) => wrong.some((key) => f.id === `${id}-${key}`))?.focus();
        setShown(true);
        const mistakes = Object.keys(addressErrors(value));
        if (mistakes.length) {
          goToFirst(mistakes);
          return;
        }
        setSaving(true);
        try {
          const problems = await onSave(value);
          if (problems?.length) {
            setServerErrors(Object.fromEntries(problems.map((p) => [p.field, p.message])));
            goToFirst(problems.map((p) => p.field));
          }
        } finally {
          setSaving(false);
        }
      }}
    >
      <p className="font-semibold sm:col-span-2">{title}</p>
      {FIELDS.map((f) => {
        const error = errors[f.key] || undefined;
        return (
          <div key={f.key} className={f.wide ? "sm:col-span-2" : ""}>
            <label htmlFor={`${id}-${f.key}`} className="mb-1 block text-sm font-medium">
              {f.label}
              {f.optional && <span className="font-normal text-muted"> (optional)</span>}
            </label>
            <input
              id={`${id}-${f.key}`}
              className={input}
              maxLength={f.max}
              inputMode={f.inputMode}
              autoComplete={f.autoComplete}
              value={value[f.key]}
              aria-invalid={!!error}
              aria-describedby={error ? `${id}-${f.key}-error` : undefined}
              onChange={(e) => change(f.key, e.target.value)}
            />
            {error && (
              <p id={`${id}-${f.key}-error`} className="mt-1 text-sm text-problem">
                {error}
              </p>
            )}
          </div>
        );
      })}
      <div>
        <label htmlFor={`${id}-state`} className="mb-1 block text-sm font-medium">
          State
        </label>
        <select
          id={`${id}-state`}
          className={input}
          value={value.state}
          aria-invalid={!!errors.state}
          onChange={(e) => change("state", e.target.value)}
        >
          <option value="">Choose…</option>
          {INDIAN_STATES.map((s) => (
            <option key={s.code} value={s.code}>
              {s.name}
            </option>
          ))}
        </select>
        {errors.state && <p className="mt-1 text-sm text-problem">{errors.state}</p>}
      </div>
      {showDefaultOption && (
        <label className="flex min-h-11 items-center gap-2 sm:col-span-2">
          <input
            type="checkbox"
            checked={value.isDefault}
            onChange={(e) => change("isDefault", e.target.checked)}
            className="size-5 accent-[var(--brand)]"
          />
          Use as my default address
        </label>
      )}
      {errors.address && <p className="text-sm text-problem sm:col-span-2">{errors.address}</p>}
      <div className="flex flex-wrap gap-3 sm:col-span-2">
        <button type="submit" className={mainButton} disabled={saving}>
          {saving && <Spinner />}
          {saving ? "Saving…" : submitLabel}
        </button>
        {onCancel && (
          <button type="button" className={outlineButton} onClick={onCancel} disabled={saving}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}
