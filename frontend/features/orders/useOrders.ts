"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiFailure } from "@/features/account/useAccount";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";

export type Order = Schemas["Order"];
export type Quote = Schemas["Quote"];

const orderKey = (n: string) => ["orders", "one", n] as const;
const quoteKey = (addressId: string | undefined) => ["cart", "quote", addressId ?? null] as const;

export function useOrders(page: number) {
  return useQuery({
    queryKey: ["orders", "list", page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/orders", { params: { query: { page } } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

/** @param refetch asks again every 2 seconds while it says yes for the latest answer */
export function useOrder(n: string, refetch: (order: Order | undefined) => boolean = () => false) {
  return useQuery({
    queryKey: orderKey(n),
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/orders/{n}", { params: { path: { n } } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    refetchInterval: (query) => (refetch(query.state.data) ? 2000 : false),
  });
}

/** Under "cart", because it changes whenever the cart does. */
export function useQuote(addressId: string | undefined, enabled: boolean) {
  return useQuery({
    queryKey: quoteKey(addressId),
    enabled,
    queryFn: async () => {
      const { data, error } = await browserApi().POST("/api/v1/checkout/quote", { body: { addressId: addressId ?? null } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function usePlaceOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ key, order }: { key: string; order: Schemas["OrderForm"] }) => {
      const { data, error } = await browserApi().POST("/api/v1/orders", {
        params: { header: { "Idempotency-Key": key } },
        body: order,
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["orders"] });
      queryClient.invalidateQueries({ queryKey: ["cart", "saved"] });
    },
    onError: (e, { order }) => {
      const error = e instanceof ApiFailure ? e.error : undefined;
      if (error?.code === "TOTAL_CHANGED") queryClient.setQueryData(quoteKey(order.addressId), error.details as Quote);
      else queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
  });
}

export function useOrderActions(n: string) {
  const queryClient = useQueryClient();
  const show = (order: Order) => {
    queryClient.setQueryData(orderKey(n), order);
    queryClient.invalidateQueries({ queryKey: ["orders", "list"] });
  };
  const latest = () => queryClient.invalidateQueries({ queryKey: orderKey(n) });
  return {
    cancel: useMutation({
      mutationFn: async () => {
        const { data, error } = await browserApi().POST("/api/v1/orders/{n}/cancel", { params: { path: { n } } });
        if (!data) throw new ApiFailure(error as ApiError);
        return data;
      },
      onSuccess: show,
      onError: latest,
    }),
    payAgain: useMutation({
      mutationFn: async () => {
        const { data, error } = await browserApi().POST("/api/v1/orders/{n}/payments", { params: { path: { n } } });
        if (!data) throw new ApiFailure(error as ApiError);
        return data.paymentUrl;
      },
      onSuccess: (paymentUrl) => window.location.assign(paymentUrl),
      onError: latest,
    }),
    check: useMutation({
      mutationFn: async () => {
        const { data, error } = await browserApi().POST("/api/v1/orders/{n}/payments/check", { params: { path: { n } } });
        if (!data) throw new ApiFailure(error as ApiError);
        return data;
      },
      onSuccess: show,
    }),
  };
}
