export function Switch({ checked, disabled, onChange, children }: {
  checked: boolean; disabled?: boolean; onChange: (v: boolean) => void; children: React.ReactNode;
}) {
  return (
    <label className={`flex min-h-11 items-center gap-3 ${disabled ? "opacity-60" : "cursor-pointer"}`}>
      <span className="relative inline-flex">
        <input type="checkbox" role="switch" checked={checked} disabled={disabled} onChange={(e) => onChange(e.target.checked)} className="peer sr-only" />
        <span className="h-6 w-11 rounded-full bg-line transition-colors peer-checked:bg-brand peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-brand" />
        <span className="absolute top-0.5 left-0.5 size-5 rounded-full bg-white transition-transform peer-checked:translate-x-5" />
      </span>
      {children}
    </label>
  );
}
