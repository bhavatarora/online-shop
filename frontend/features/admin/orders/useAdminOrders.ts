"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";

export type AdminOrderRow = Schemas["AdminOrderRow"];
export type AdminOrder = Schemas["AdminOrder"];
export type AdminAction = AdminOrder["allowedActions"][number];
export type Attention = AdminOrderRow["attention"][number];

export type OrderFilters = {
  q: string;
  status: AdminOrderRow["status"] | "";
  paymentMethod: AdminOrderRow["paymentMethod"] | "";
  source: AdminOrderRow["source"] | "";
  attention: Attention | "";
};

export const NO_FILTERS: OrderFilters = { q: "", status: "", paymentMethod: "", source: "", attention: "" };

export function useAdminOrders(filters: OrderFilters, page: number) {
  return useQuery({
    queryKey: ["admin", "orders", filters, page],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/orders", {
        params: {
          query: {
            q: filters.q || undefined,
            status: filters.status || undefined,
            paymentMethod: filters.paymentMethod || undefined,
            source: filters.source || undefined,
            attention: filters.attention || undefined,
            page,
          },
        },
      });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    placeholderData: keepPreviousData,
  });
}

export function useAttentionCounts() {
  return useQuery({
    queryKey: ["admin", "orders", "attention"],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/orders/attention");
      if (!data) throw new ApiFailure(error as ApiError);
      return data as Partial<Record<Attention, number>>;
    },
  });
}

export function useAdminOrder(number: string) {
  return useQuery({
    queryKey: ["admin", "order", number],
    queryFn: async () => {
      const { data, error } = await browserApi().GET("/api/v1/admin/orders/{n}", { params: { path: { n: number } } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
  });
}

/** What each step sends; steps without data send nothing. */
export type StepRequest =
  | { step: "confirm" | "pack" }
  | { step: "cancel" | "attempt-failed" | "notes"; body: Schemas["OrderNoteForm"] }
  | { step: "book"; body: Schemas["BookForm"] }
  | { step: "ship"; body: Schemas["ShipForm"] }
  | { step: "deliver"; body: Schemas["DeliverForm"] }
  | { step: "not-delivered"; body: Schemas["NotDeliveredForm"] }
  | { step: "restock"; body: Schemas["RestockLine"][] }
  | { step: "resend"; body: Schemas["ResendForm"] }
  | { step: "correct"; body: Schemas["CorrectForm"] }
  | { step: "refund"; body: Schemas["RefundForm"] }
  | { step: "return"; key: string; body: Schemas["ReturnForm"] }
  | { step: "return-approve" | "return-receive"; id: string }
  | { step: "return-reject"; id: string; body: Schemas["RejectForm"] }
  | { step: "return-accept"; id: string; body: Schemas["AcceptForm"] }
  | { step: "payment-received"; id: string; body: Schemas["ReferenceForm"] }
  | { step: "refund-retry"; id: string }
  | { step: "refund-sent"; id: string; body: Schemas["TransferForm"] };

async function send(number: string, request: StepRequest): Promise<AdminOrder> {
  const api = browserApi();
  const path = { params: { path: { n: number } } };
  const result = await (() => {
    switch (request.step) {
      case "confirm":
        return api.POST("/api/v1/admin/orders/{n}/confirm", path);
      case "pack":
        return api.POST("/api/v1/admin/orders/{n}/pack", path);
      case "cancel":
        return api.POST("/api/v1/admin/orders/{n}/cancel", { ...path, body: request.body });
      case "attempt-failed":
        return api.POST("/api/v1/admin/orders/{n}/attempt-failed", { ...path, body: request.body });
      case "notes":
        return api.POST("/api/v1/admin/orders/{n}/notes", { ...path, body: request.body });
      case "book":
        return api.POST("/api/v1/admin/orders/{n}/book", { ...path, body: request.body });
      case "ship":
        return api.POST("/api/v1/admin/orders/{n}/ship", { ...path, body: request.body });
      case "deliver":
        return api.POST("/api/v1/admin/orders/{n}/deliver", { ...path, body: request.body });
      case "not-delivered":
        return api.POST("/api/v1/admin/orders/{n}/not-delivered", { ...path, body: request.body });
      case "restock":
        return api.POST("/api/v1/admin/orders/{n}/restock", { ...path, body: request.body });
      case "resend":
        return api.POST("/api/v1/admin/orders/{n}/resend", { ...path, body: request.body });
      case "correct":
        return api.POST("/api/v1/admin/orders/{n}/correct", { ...path, body: request.body });
      case "refund":
        return api.POST("/api/v1/admin/orders/{n}/refund", { ...path, body: request.body });
      case "return":
        return api.POST("/api/v1/admin/orders/{n}/returns", {
          params: { path: { n: number }, header: { "Idempotency-Key": request.key } },
          body: request.body,
        });
      case "return-approve":
        return api.POST("/api/v1/admin/returns/{id}/approve", { params: { path: { id: request.id } } });
      case "return-receive":
        return api.POST("/api/v1/admin/returns/{id}/receive", { params: { path: { id: request.id } } });
      case "return-reject":
        return api.POST("/api/v1/admin/returns/{id}/reject", { params: { path: { id: request.id } }, body: request.body });
      case "return-accept":
        return api.POST("/api/v1/admin/returns/{id}/accept", { params: { path: { id: request.id } }, body: request.body });
      case "payment-received":
        return api.POST("/api/v1/admin/payments/{id}/received", { params: { path: { id: request.id } }, body: request.body });
      case "refund-retry":
        return api.POST("/api/v1/admin/refunds/{id}/retry", { params: { path: { id: request.id } } });
      case "refund-sent":
        return api.POST("/api/v1/admin/refunds/{id}/sent", { params: { path: { id: request.id } }, body: request.body });
    }
  })();
  if (!result.data) throw new ApiFailure(result.error as ApiError);
  return result.data;
}

/** One step on an order. The answer is the order afterwards; lists and counts load again. */
export function useOrderStep(number: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: StepRequest) => send(number, request),
    onSuccess: (order) => {
      queryClient.setQueryData(["admin", "order", number], order);
      queryClient.invalidateQueries({ queryKey: ["admin", "orders"] });
      queryClient.invalidateQueries({ queryKey: ["admin", "stock"] });
    },
    onError: (error) => {
      // Someone else changed the order: show the latest, while the typed data stays in the form.
      if (error instanceof ApiFailure && error.error?.code === "STATUS_CHANGED") {
        queryClient.invalidateQueries({ queryKey: ["admin", "order", number] });
      }
    },
  });
}
