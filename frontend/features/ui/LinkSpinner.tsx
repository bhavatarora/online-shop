"use client";

import { useLinkStatus } from "next/link";
import { Spinner } from "./Spinner";

/** Inside a Link with position "relative": covers it with a spinner while the next page is loading. */
export function LinkSpinner() {
  const { pending } = useLinkStatus();
  return pending ? (
    <span className="absolute inset-0 flex items-center justify-center rounded-[8px] bg-page text-brand">
      <Spinner />
    </span>
  ) : null;
}
