"use client";

import { useSyncExternalStore } from "react";

const noChanges = () => () => {};

/** False on the server and for the first drawing in the browser, which must match what the server sent. */
export function useInBrowser() {
  return useSyncExternalStore(noChanges, () => true, () => false);
}
