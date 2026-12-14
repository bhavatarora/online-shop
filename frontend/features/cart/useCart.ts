"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { useMemo, useSyncExternalStore } from "react";
import { ApiFailure } from "@/features/account/useAccount";
import { ME_KEY, useMe } from "@/features/identity/useMe";
import { useInBrowser } from "@/features/ui/useInBrowser";
import { browserApi, quietBrowserApi, type ApiError } from "@/lib/api/client";
import type { Cart } from "@/lib/types";
import { count, MAX_ITEMS, parseLines, withLine, withoutLine, withQuantities, type Line } from "./cart-lines";
import { readVisitorCart, subscribeVisitorCart, writeVisitorCart } from "./visitor-cart";

const SAVED = ["cart", "saved"] as const;
const CHANGE = ["cart", "change"] as const;
const EMPTY: Cart = { items: [], itemsTotalPaise: 0, canCheckout: false };

/** After login, what was collected as a visitor is sent once and then belongs to the saved cart. */
async function loadSavedCart(queryClient: QueryClient): Promise<Cart> {
  const collected = parseLines(readVisitorCart());
  const { data, error } = collected.length
    ? await quietBrowserApi().POST("/api/v1/cart/merge", { body: collected })
    : await quietBrowserApi().GET("/api/v1/cart");
  if (!data) {
    const failure = new ApiFailure(error as ApiError);
    // The login ended while the page was open: go on as a visitor instead of leaving the page for the login.
    if (failure.error?.code === "LOGIN_REQUIRED") queryClient.invalidateQueries({ queryKey: ME_KEY });
    throw failure;
  }
  if (collected.length) writeVisitorCart([]);
  return data;
}

async function loadPreview(lines: Line[]): Promise<Cart> {
  const { data, error } = await browserApi().POST("/api/v1/cart/preview", { body: lines });
  if (!data) throw new ApiFailure(error as ApiError);
  const known = lines.filter((l) => data.items.some((i) => i.variantId === l.variantId));
  if (known.length < lines.length) writeVisitorCart(known);
  return data;
}

export function cartFailureText(e: unknown): string {
  const code = e instanceof ApiFailure ? e.error?.code : undefined;
  if (code === "NOT_FOUND") return "This item is no longer sold.";
  if (code === "VALIDATION_FAILED") return `Your cart is full: at most ${MAX_ITEMS} different items.`;
  return "Could not change the cart. Please try again.";
}

/** One cart for the header, product page, cart and checkout: saved for customers, in the browser for visitors. */
export function useCart() {
  const queryClient = useQueryClient();
  const inBrowser = useInBrowser();
  const { data: me, isError: meFailed } = useMe();
  const stored = useSyncExternalStore(subscribeVisitorCart, readVisitorCart, () => "");
  const lines = useMemo(() => parseLines(stored), [stored]);
  const customer = me?.loggedIn === true;
  const visitor = me?.loggedIn === false;

  const saved = useQuery({ queryKey: SAVED, enabled: customer, queryFn: () => loadSavedCart(queryClient) });
  const preview = useQuery({
    queryKey: ["cart", "preview", lines],
    enabled: visitor && lines.length > 0,
    queryFn: () => loadPreview(lines),
    placeholderData: keepPreviousData,
  });

  const change = useMutation({
    mutationKey: CHANGE,
    scope: { id: "cart" }, // one after the other, so quick clicks arrive in the right order
    mutationFn: async ({ variantId, quantity }: { variantId: string; quantity: number | null }) => {
      const path = { variantId };
      const { data, error } = quantity === null
        ? await browserApi().DELETE("/api/v1/cart/items/{variantId}", { params: { path } })
        : await browserApi().PUT("/api/v1/cart/items/{variantId}", { params: { path }, body: { quantity } });
      if (!data) throw new ApiFailure(error as ApiError);
      return data;
    },
    onMutate: async ({ variantId, quantity }) => {
      await queryClient.cancelQueries({ queryKey: SAVED });
      queryClient.setQueryData<Cart>(SAVED, (old) =>
        old && withQuantities(old, quantity === null ? withoutLine(old.items, variantId) : withLine(old.items, variantId, quantity)));
    },
    onSuccess: (cart) => {
      // With another change waiting, this answer is already old.
      if (queryClient.isMutating({ mutationKey: CHANGE }) === 1) queryClient.setQueryData(SAVED, cart);
    },
    onError: () => queryClient.invalidateQueries({ queryKey: SAVED }),
  });

  const ready = inBrowser && (customer ? !saved.isPending : visitor && (lines.length === 0 || !preview.isPending));
  const cart = !ready ? EMPTY : customer ? (saved.data ?? EMPTY) : lines.length ? withQuantities(preview.data ?? EMPTY, lines) : EMPTY;
  const isError = inBrowser && (meFailed || (customer ? saved.isError && !saved.data : visitor && lines.length > 0 && preview.isError && !preview.data));

  return {
    ...cart,
    count: !inBrowser ? 0 : customer ? count(cart.items) : visitor ? count(lines) : 0,
    isLoading: !ready && !isError,
    isError,
    saving: change.isPending,
    failure: change.isError ? cartFailureText(change.error) : null,

    /** Adds the item or sets its quantity. Rejected if it could not be saved. */
    setQuantity: async (variantId: string, quantity: number) => {
      if (customer) {
        await change.mutateAsync({ variantId, quantity });
        return;
      }
      const current = parseLines(readVisitorCart());
      const next = withLine(current, variantId, quantity);
      if (next.length > MAX_ITEMS) throw new ApiFailure({ status: 422, code: "VALIDATION_FAILED", title: "", requestId: "" });
      writeVisitorCart(next);
    },

    remove: (variantId: string) => {
      if (customer) change.mutate({ variantId, quantity: null });
      else writeVisitorCart(withoutLine(parseLines(readVisitorCart()), variantId));
    },
  };
}
