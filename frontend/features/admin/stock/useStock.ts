"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";

export type StockRow = Schemas["StockRow"];
export type StockFilter = "ALL" | "OUT_OF_STOCK" | "SHORTFALL";

export function useStock(q: string, filter: StockFilter, page: number) {
  return useQuery({
    queryKey: ["admin", "stock", "list", q, filter, page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/stock", {
        params: { query: { q: q || undefined, filter, page } },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useMovements(variantId: string, page: number) {
  return useQuery({
    queryKey: ["admin", "stock", "movements", variantId, page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/stock/{variantId}/movements", {
        params: { path: { variantId }, query: { page } },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useReservations(variantId: string) {
  return useQuery({
    queryKey: ["admin", "stock", "reservations", variantId],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/stock/{variantId}/reservations", {
        params: { path: { variantId } },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

export function useStockEntry(variantId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ key, entry }: { key: string; entry: Schemas["StockEntryForm"] }) => {
      const { data, error } = await browserApi().POST("/api/v1/admin/stock/{variantId}/entries", {
        params: { path: { variantId }, header: { "Idempotency-Key": key } },
        body: entry,
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    // After a failure too: it may mean that someone else changed the stock.
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: ["admin", "stock"] });
    },
  });
}

/** The newest movement always has the current number on hand. */
export async function currentOnHand(variantId: string): Promise<number | undefined> {
  const { data } = await browserApi().GET("/api/v1/admin/stock/{variantId}/movements", { params: { path: { variantId } } });
  return data && (data.items[0]?.onHandAfter ?? 0);
}
