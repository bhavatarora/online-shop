"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";

export type ProductForm = Schemas["ProductForm"];
export type ProductRow = Schemas["ProductRow"];
export type ProductStatus = NonNullable<ProductForm["status"]>;

export function useProducts(q: string, status: ProductStatus | "", page: number) {
  return useQuery({
    queryKey: ["admin", "products", q, status, page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/products", {
        params: { query: { q: q || undefined, status: status || undefined, page } },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useProduct(id: string | undefined) {
  return useQuery({
    queryKey: ["admin", "product", id],
    enabled: !!id,
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/products/{id}", { params: { path: { id: id! } } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

export function useSaveProduct() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (form: ProductForm) => {
      const api = browserApi();
      const { data, error } = form.id
        ? await api.PUT("/api/v1/admin/products/{id}", { params: { path: { id: form.id } }, body: form })
        : await api.POST("/api/v1/admin/products", { body: form });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: (data) => {
      queryClient.setQueryData(["admin", "product", data.id], data);
      queryClient.invalidateQueries({ queryKey: ["admin", "products"] });
    },
  });
}

export function useProductStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, version, action }: { id: string; version: number; action: "publish" | "archive" }) => {
      const options = { params: { path: { id } }, body: { version } };
      const { data, error } = action === "publish"
        ? await browserApi().POST("/api/v1/admin/products/{id}/publish", options)
        : await browserApi().POST("/api/v1/admin/products/{id}/archive", options);
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: (data) => {
      queryClient.setQueryData(["admin", "product", data.id], data);
      queryClient.invalidateQueries({ queryKey: ["admin", "products"] });
    },
  });
}

export function usePricePreview(mrpPaise: number, discountPercent: number) {
  const [args, setArgs] = useState({ mrpPaise, discountPercent });
  useEffect(() => {
    const timer = setTimeout(() => setArgs({ mrpPaise, discountPercent }), 300);
    return () => clearTimeout(timer);
  }, [mrpPaise, discountPercent]);
  const valid = args.mrpPaise >= 100 && args.mrpPaise <= 100_000_000 && args.discountPercent >= 0 && args.discountPercent <= 90;
  return useQuery({
    queryKey: ["admin", "price-preview", args.mrpPaise, args.discountPercent],
    enabled: valid,
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/price-preview", { params: { query: args } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data.pricePaise;
    },
    staleTime: Infinity,
  });
}
