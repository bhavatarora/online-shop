export const LOGIN_ERRORS: Record<string, string> = {
  cancelled: "The login was cancelled. You can try again whenever you like.",
  blocked: "Your account has been blocked, so you cannot log in. If you think this is a mistake, please contact us. Our email address and phone number are at the bottom of this page.",
  failed: "The login did not work. Please try again.",
};

/** A safe place to return to after login: a path on this site, otherwise the home page. */
export function safeReturnTo(value: string | undefined | null): string {
  if (!value || !value.startsWith("/") || value.startsWith("//") || /[\\\u0000-\u001f\u007f]/.test(value)) return "/";
  if (value.startsWith("/login")) return "/";
  return value.length > 500 ? "/" : value;
}
