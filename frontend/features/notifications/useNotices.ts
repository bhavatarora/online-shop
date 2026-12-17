"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";

export type Notice = Schemas["Notice"];
/** The customer's own bell, or the shop's bell that all admins share. */
export type Audience = "customer" | "admin";

const noticesKey = (audience: Audience) => ["notices", audience] as const;

export function useNotices(audience: Audience, page: number) {
  return useQuery({
    queryKey: [...noticesKey(audience), page],
    queryFn: async () => {
      const api = browserApi();
      const query = { params: { query: { page } } };
      const { data, error } = audience === "admin"
        ? await api.GET("/api/v1/admin/notifications", query)
        : await api.GET("/api/v1/notifications", query);
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useReadAll(audience: Audience) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const api = browserApi();
      const { error, response } = audience === "admin"
        ? await api.POST("/api/v1/admin/notifications/read-all")
        : await api.POST("/api/v1/notifications/read-all");
      // A 204 has no body, so a failure is known by its status.
      if (!response.ok) throw new ApiFailure(error as unknown as ApiError);
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: noticesKey(audience) }),
  });
}

/**
 * Listens for "refresh" from the backend while the page is open, and loads what may have changed: the notices, and
 * the orders the notices are about. The browser reconnects by itself after a dropped connection.
 */
export function useLiveUpdates(audience: Audience) {
  const queryClient = useQueryClient();
  useEffect(() => {
    const source = new EventSource(audience === "admin" ? "/api/v1/admin/events" : "/api/v1/events");
    const refresh = () => {
      queryClient.invalidateQueries({ queryKey: noticesKey(audience) });
      queryClient.invalidateQueries({ queryKey: audience === "admin" ? ["admin", "orders"] : ["orders"] });
    };
    source.addEventListener("refresh", refresh);
    return () => {
      source.removeEventListener("refresh", refresh);
      source.close();
    };
  }, [audience, queryClient]);
}
