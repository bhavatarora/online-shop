"use client";

import { useId, useState } from "react";
import type { Address } from "@/lib/types";
import { addressErrors, normalisePhone, type AddressInput } from "@/lib/address-rules";
import { INDIAN_STATES } from "@/lib/indian-states";
import { outlineButton } from "@/features/ui/button";

const EMPTY: AddressInput = { recipientName: "", phone: "", line1: "", line2: "", landmark: "", city: "", state: "", pinCode: "" };

const FIELDS: { key: keyof AddressInput; label: string; max: number; optional?: boolean; inputMode?: "numeric" | "tel"; autoComplete?: string }[] = [
  { key: "recipientName", label: "Full name", max: 100, autoComplete: "name" },
  { key: "phone", label: "Mobile number", max: 15, inputMode: "tel", autoComplete: "tel" },
  { key: "line1", label: "House number and street", max: 150, autoComplete: "address-line1" },
  { key: "line2", label: "Area", max: 150, optional: true, autoComplete: "address-line2" },
  { key: "landmark", label: "Landmark", max: 100, optional: true },
  { key: "city", label: "City or town", max: 80, autoComplete: "address-level2" },
  { key: "pinCode", label: "PIN code", max: 6, inputMode: "numeric", autoComplete: "postal-code" },
];

const input = "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none aria-[invalid=true]:border-problem";

export function AddressForm({ onSave, onCancel }: { onSave: (a: Address) => void; onCancel?: () => void }) {
  const id = useId();
  const [value, setValue] = useState(EMPTY);
  const [shown, setShown] = useState(false);
  const errors = addressErrors(value);

  return (
    <form
      noValidate
      className="mt-3 grid gap-3 rounded-[8px] border border-line p-4 sm:grid-cols-2"
      onSubmit={(e) => {
        e.preventDefault();
        setShown(true);
        if (Object.keys(errors).length) return;
        onSave({
          id: `new-${Date.now()}`,
          recipientName: value.recipientName.trim(),
          phone: normalisePhone(value.phone)!,
          line1: value.line1.trim(),
          line2: value.line2.trim() || undefined,
          landmark: value.landmark.trim() || undefined,
          city: value.city.trim(),
          state: value.state,
          pinCode: value.pinCode.trim(),
          isDefault: false,
        });
      }}
    >
      <p className="font-semibold sm:col-span-2">New address</p>
      {FIELDS.map((f) => {
        const error = shown ? errors[f.key] : undefined;
        return (
          <div key={f.key} className={f.key === "line1" || f.key === "line2" ? "sm:col-span-2" : ""}>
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
              onChange={(e) => setValue({ ...value, [f.key]: e.target.value })}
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
          aria-invalid={shown && !!errors.state}
          onChange={(e) => setValue({ ...value, state: e.target.value })}
        >
          <option value="">Choose…</option>
          {INDIAN_STATES.map((s) => (
            <option key={s}>{s}</option>
          ))}
        </select>
        {shown && errors.state && <p className="mt-1 text-sm text-problem">{errors.state}</p>}
      </div>
      <div className="flex flex-wrap gap-3 sm:col-span-2">
        <button type="submit" className={outlineButton}>
          Use this address
        </button>
        {onCancel && (
          <button type="button" className="min-h-11 px-3 text-muted hover:text-ink" onClick={onCancel}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}
