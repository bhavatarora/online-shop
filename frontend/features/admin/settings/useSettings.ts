"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiFailure } from "@/features/account/useAccount";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";

export type Setting = Schemas["Setting"];
export type ServiceArea = Schemas["ServiceArea"];

const KEY = ["admin", "settings"] as const;

export function useSettings() {
  return useQuery({
    queryKey: [...KEY, "values"],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/settings");
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

export function useSaveSettings() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (values: Record<string, string>) => {
      const { data, error } = await browserApi().PUT("/api/v1/admin/settings", { body: values });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: (data) => {
      queryClient.setQueryData([...KEY, "values"], data);
      queryClient.invalidateQueries({ queryKey: [...KEY, "changes"] });
    },
  });
}

export function useChanges(page: number) {
  return useQuery({
    queryKey: [...KEY, "changes", page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/settings/changes", { params: { query: { page } } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useServiceAreas(q: string, page: number) {
  return useQuery({
    queryKey: [...KEY, "areas", q, page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/service-areas", { params: { query: { q: q || undefined, page } } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useServiceAreaChanges() {
  const queryClient = useQueryClient();
  const onSuccess = () => Promise.all([
    queryClient.invalidateQueries({ queryKey: [...KEY, "areas"] }),
    queryClient.invalidateQueries({ queryKey: [...KEY, "changes"] }),
  ]);
  return {
    add: useMutation({
      mutationFn: async (body: Schemas["AddAreasForm"]) => {
        const { error } = await browserApi().POST("/api/v1/admin/service-areas", { body });
        if (error) throw new ApiFailure(error as ApiError);
      },
      onSuccess,
    }),
    change: useMutation({
      mutationFn: async ({ pinCode, areaName, active }: ServiceArea) => {
        const { error } = await browserApi().PUT("/api/v1/admin/service-areas/{pinCode}", {
          params: { path: { pinCode } }, body: { areaName, active },
        });
        if (error) throw new ApiFailure(error as ApiError);
      },
      onSuccess,
    }),
  };
}
