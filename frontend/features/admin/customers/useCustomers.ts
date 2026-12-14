"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";

export type CustomerRow = Schemas["CustomerRow"];
export type CustomerDetail = Schemas["CustomerDetail"];

export function useCustomers(q: string, page: number) {
  return useQuery({
    queryKey: ["admin", "customers", q, page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/customers", {
        params: { query: { q: q || undefined, page } },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useCustomer(accountId: string) {
  return useQuery({
    queryKey: ["admin", "customer", accountId],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/customers/{accountId}", {
        params: { path: { accountId } },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

/** Block or unblock with a reason; the answer is the updated customer. */
export function useBlock(accountId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ block, reason }: { block: boolean; reason: string }) => {
      const api = browserApi();
      const options = { params: { path: { accountId } }, body: { reason } };
      const { data, error } = block
        ? await api.POST("/api/v1/admin/customers/{accountId}/block", options)
        : await api.POST("/api/v1/admin/customers/{accountId}/unblock", options);
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: (data) => {
      queryClient.setQueryData(["admin", "customer", accountId], data);
      queryClient.invalidateQueries({ queryKey: ["admin", "customers"] });
    },
  });
}
