"use client";

/**
 * Compact − 1 + control. The buttons look 36 px but each has a 44 px touch area
 * (LLD section 9), so the control stays small without being hard to tap.
 */
export function QuantityStepper({
  value,
  max,
  onChange,
  label,
}: {
  value: number;
  max: number;
  onChange: (n: number) => void;
  label: string;
}) {
  const button =
    "relative flex size-9 items-center justify-center text-lg text-ink after:absolute after:-inset-1 after:content-[''] hover:bg-grey disabled:text-line disabled:hover:bg-transparent";
  return (
    <div role="group" aria-label={label} className="inline-flex items-center rounded-[8px] border border-line">
      <button type="button" className={`${button} rounded-l-[8px]`} disabled={value <= 1} onClick={() => onChange(value - 1)} aria-label="One less">
        −
      </button>
      <output aria-live="polite" className="w-8 text-center font-medium tabular-nums">
        {value}
      </output>
      <button type="button" className={`${button} rounded-r-[8px]`} disabled={value >= max} onClick={() => onChange(value + 1)} aria-label="One more">
        +
      </button>
    </div>
  );
}
