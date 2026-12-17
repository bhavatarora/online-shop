/*
 * Button styles: one filled green main button per screen,
 * others outlined, delete and cancel actions in red text. 44 px touch targets.
 */
const base =
  "inline-flex min-h-11 items-center justify-center gap-2 rounded-[8px] px-4 text-base font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50";

export const mainButton = `${base} bg-brand text-white hover:bg-brand-hover`;
export const outlineButton = `${base} border border-line bg-page text-ink hover:border-brand hover:text-brand`;
export const dangerButton = `${base} text-problem hover:bg-grey`;
export const linkText = "text-brand underline-offset-2 hover:underline";

/*
 * A table row that opens its details from anywhere on it: the row gets `clickableRow`, and its one link `rowLink`,
 * whose area is stretched over the whole row. It stays a real link, so Ctrl+click, a new tab and the keyboard work.
 */
export const clickableRow = "relative cursor-pointer hover:bg-grey";
export const rowLink =
  "font-medium text-brand after:absolute after:inset-0 after:content-[''] hover:underline focus-visible:outline-none focus-visible:after:outline-2 focus-visible:after:outline-brand";
