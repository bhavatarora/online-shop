/*
 * Button styles (LLD section 9): one filled green main button per screen,
 * others outlined, delete and cancel actions in red text. 44 px touch targets.
 */
const base =
  "inline-flex min-h-11 items-center justify-center gap-2 rounded-[8px] px-4 text-base font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50";

export const mainButton = `${base} bg-brand text-white hover:bg-brand-hover`;
export const outlineButton = `${base} border border-line bg-page text-ink hover:border-brand hover:text-brand`;
export const dangerButton = `${base} text-problem hover:bg-grey`;
export const linkText = "text-brand underline-offset-2 hover:underline";
