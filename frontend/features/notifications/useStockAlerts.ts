"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { browserApi, type ApiError } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";

const ALERTS_KEY = ["stock-alerts"] as const;

/** The items the logged-in customer waits for; nothing is asked for a visitor. */
export function useStockAlerts(loggedIn: boolean) {
  return useQuery({
    queryKey: ALERTS_KEY,
    enabled: loggedIn,
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/stock-alerts");
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

export function useStockAlert() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ variantId, wait }: { variantId: string; wait: boolean }) => {
      const api = browserApi();
      const options = { params: { path: { variantId } } };
      const { error, response } = wait
        ? await api.PUT("/api/v1/stock-alerts/{variantId}", options)
        : await api.DELETE("/api/v1/stock-alerts/{variantId}", options);
      // A 204 has no body, so a failure is known by its status.
      if (!response.ok) throw new ApiFailure(error as unknown as ApiError);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ALERTS_KEY }),
  });
}
