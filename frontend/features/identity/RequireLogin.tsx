"use client";

import { useEffect } from "react";
import { Loading } from "@/features/ui/Spinner";
import { useInBrowser } from "@/features/ui/useInBrowser";
import { loginUrl } from "@/lib/api/client";
import { useMe } from "./useMe";

/** Visitors go to the login and come back to the same page. */
export function RequireLogin({ children }: { children: React.ReactNode }) {
  const inBrowser = useInBrowser();
  const { data: me, isError } = useMe();
  const visitor = me?.loggedIn === false;

  useEffect(() => {
    if (visitor) window.location.assign(loginUrl(window.location.pathname + window.location.search));
  }, [visitor]);

  if (inBrowser && isError) return <p role="alert" className="text-problem">Could not check your login. Please reload the page.</p>;
  if (!inBrowser || !me?.loggedIn) return <Loading>Checking your login…</Loading>;
  return <>{children}</>;
}
