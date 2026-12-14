"use client";

import { useTransition } from "react";
import { mainButton } from "@/features/ui/button";
import { Spinner } from "@/features/ui/Spinner";

export default function ShopError({ retry }: { error: unknown; retry: () => void }) {
  const [trying, startTrying] = useTransition();
  return (
    <div role="alert" className="rounded-[8px] bg-grey px-4 py-16 text-center">
      <h1 className="text-2xl font-semibold">This page could not be loaded</h1>
      <p className="mt-1 mb-6 text-muted">The shop may be busy for a moment. Please try again.</p>
      <button type="button" className={mainButton} disabled={trying} onClick={() => startTrying(() => retry())}>
        {trying && <Spinner />}
        Try again
      </button>
    </div>
  );
}
