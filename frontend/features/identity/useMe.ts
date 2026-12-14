"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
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

/** Afterwards all data held by TanStack Query is cleared, so nothing of the last user stays in the browser. */
export function useLogout() {
  const queryClient = useQueryClient();
  const router = useRouter();
  return useMutation({
    mutationFn: async (everywhere: boolean) => {
      const api = browserApi();
      const { error } = everywhere ? await api.POST("/api/v1/auth/logout-all") : await api.POST("/api/v1/auth/logout");
      if (error) throw new Error("Logout failed");
    },
    onSuccess: () => {
      queryClient.clear();
      router.push("/");
      router.refresh();
    },
  });
}
