"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { browserApi, type Schemas } from "@/lib/api/client";

/** The UI keeps no login data of its own; GET /me is the only source. */
export type Me = Schemas["Me"];

export const ME_KEY = ["me"] as const;

export function useMe() {
  return useQuery({
    queryKey: ME_KEY,
    queryFn: async (): Promise<Me> => {
      const { data, error } = await browserApi().GET("/api/v1/me");
      if (error || !data) throw new Error("Could not check the login");
      return data;
    },
    staleTime: 60_000,
  });
}

/** The home page is loaded afresh, so nothing of the last user stays in memory, including pages Next.js keeps hidden. */
export function useLogout() {
  return useMutation({
    mutationFn: async (everywhere: boolean) => {
      const api = browserApi();
      const { error } = everywhere ? await api.POST("/api/v1/auth/logout-all") : await api.POST("/api/v1/auth/logout");
      if (error) throw new Error("Logout failed");
    },
    onSuccess: () => {
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination -- a full load on purpose
      window.location.assign("/");
    },
  });
}
