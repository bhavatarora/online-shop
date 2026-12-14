"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import type { AddressValues } from "./AddressForm";

export type Account = Schemas["Account"];
export type Address = Schemas["Address"];

const ACCOUNT_KEY = ["account"] as const;
const ADDRESSES_KEY = ["addresses"] as const;

/** Thrown for answers that are not OK; carries the API error so forms can show field errors. */
export class ApiFailure extends Error {
  constructor(readonly error: ApiError | undefined) {
    super(error?.title ?? "The request failed");
  }
}

export function useAccount() {
  return useQuery({
    queryKey: ACCOUNT_KEY,
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/account");
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

export function useSaveAccount() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (form: { name: string; phone: string }) => {
      const { data, error } = await browserApi().PUT("/api/v1/account", {
        body: { name: form.name, phone: form.phone.trim() ? form.phone : null },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: (data) => {
      queryClient.setQueryData(ACCOUNT_KEY, data);
      queryClient.invalidateQueries({ queryKey: ["me"] });
    },
  });
}

export function useAddresses() {
  return useQuery({
    queryKey: ADDRESSES_KEY,
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/addresses");
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

/** The form values in the shape the API takes. */
export function toAddressForm(v: AddressValues): Schemas["AddressForm"] {
  return {
    recipientName: v.recipientName,
    phone: v.phone,
    line1: v.line1,
    line2: v.line2.trim() || null,
    landmark: v.landmark.trim() || null,
    city: v.city,
    state: v.state as Address["state"],
    pinCode: v.pinCode.trim(),
    isDefault: v.isDefault,
  };
}

/** An address as form values, for editing. */
export function toAddressValues(a: Address): AddressValues {
  return {
    recipientName: a.recipientName,
    phone: a.phone.replace(/^\+91/, ""),
    line1: a.line1,
    line2: a.line2 ?? "",
    landmark: a.landmark ?? "",
    city: a.city,
    state: a.state,
    pinCode: a.pinCode,
    isDefault: a.isDefault,
  };
}

export function useAddressChanges() {
  const queryClient = useQueryClient();
  const done = () => queryClient.invalidateQueries({ queryKey: ADDRESSES_KEY });
  const api = () => browserApi();

  const add = useMutation({
    mutationFn: async (v: AddressValues) => {
      const { data, error } = await api().POST("/api/v1/addresses", { body: toAddressForm(v) });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: done,
  });
  const change = useMutation({
    mutationFn: async ({ id, value }: { id: string; value: AddressValues }) => {
      const { data, error } = await api().PUT("/api/v1/addresses/{id}", {
        params: { path: { id } },
        body: toAddressForm(value),
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onSuccess: done,
  });
  const remove = useMutation({
    mutationFn: async (id: string) => {
      const { error, response } = await api().DELETE("/api/v1/addresses/{id}", { params: { path: { id } } });
      if (!response.ok) throw new ApiFailure(error as unknown as ApiError);
    },
    onSuccess: done,
  });
  return { add, change, remove };
}

/** Field errors of a failed save, for the form; other failures as one message. */
export function fieldErrorsOf(e: unknown): { field: string; message: string }[] {
  if (e instanceof ApiFailure && e.error?.fieldErrors?.length) return e.error.fieldErrors;
  return [{ field: "address", message: "Could not save. Please try again." }];
}
