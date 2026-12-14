/** Messages for /login?error= (LLD section 9). */
export const LOGIN_ERRORS: Record<string, string> = {
  cancelled: "The login was cancelled. You can try again whenever you like.",
  blocked: "This account cannot log in. Please contact us if you think this is a mistake.",
  failed: "The login did not work. Please try again.",
};

/** A safe place to return to after login: a path on this site, otherwise the home page. */
export function safeReturnTo(value: string | undefined | null): string {
  if (!value || !value.startsWith("/") || value.startsWith("//") || /[\\\u0000-\u001f\u007f]/.test(value)) return "/";
  if (value.startsWith("/login")) return "/";
  return value.length > 500 ? "/" : value;
}
