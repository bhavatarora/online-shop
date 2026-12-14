/*
 * Saving settings needs a recent login. If it is too old, the browser goes to the login and back, and the page starts
 * anew; what was typed waits here in the meantime.
 */
export type Tab = "settings" | "pins" | "history";
export type Draft = { tab: Tab; values?: Record<string, string>; pins?: string; areaName?: string };

const KEY = "happybag-settings-draft";

export function readDraft(): Draft | null {
  try {
    const text = sessionStorage.getItem(KEY);
    return text ? (JSON.parse(text) as Draft) : null;
  } catch {
    return null;
  }
}

export function keepDraft(draft: Draft) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify(draft));
  } catch {
    // Without storage the admin types it again.
  }
}

export function dropDraft() {
  try {
    sessionStorage.removeItem(KEY);
  } catch {
    // Nothing was kept either.
  }
}
