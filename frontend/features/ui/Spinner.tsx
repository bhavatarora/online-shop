/** Inside a button or next to a text that says what is happening. Takes the colour of the text around it. */
export function Spinner({ className = "size-5" }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" aria-hidden="true" data-spinner className={`shrink-0 animate-spin ${className}`}>
      <circle cx="12" cy="12" r="9" stroke="currentColor" strokeWidth="3" className="opacity-25" />
      <path d="M21 12a9 9 0 0 0-9-9" stroke="currentColor" strokeWidth="3" strokeLinecap="round" />
    </svg>
  );
}

/** In place of content that is not there yet. */
export function Loading({ children }: { children: React.ReactNode }) {
  return (
    <p role="status" className="flex items-center justify-center gap-3 px-4 py-12 text-muted">
      <Spinner className="size-6 text-brand" />
      {children}
    </p>
  );
}
