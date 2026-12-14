"use client";

import { useEffect, useState } from "react";
import { mainButton } from "@/features/ui/button";
import { Spinner } from "@/features/ui/Spinner";

/** A plain link: the login leaves the site for Google and comes back. */
export function GoogleLink({ href }: { href: string }) {
  const [leaving, setLeaving] = useState(false);

  // The browser's Back button can bring this page back exactly as it was left.
  useEffect(() => {
    const stop = () => setLeaving(false);
    window.addEventListener("pageshow", stop);
    return () => window.removeEventListener("pageshow", stop);
  }, []);

  return (
    <a href={href} className={`${mainButton} w-full`}
      onClick={(e) => { if (!e.ctrlKey && !e.metaKey && !e.shiftKey) setLeaving(true); }}>
      {leaving && <Spinner />}
      Continue with Google
    </a>
  );
}
