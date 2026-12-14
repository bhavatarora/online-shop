"use client";

import { useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { browserApi, type ApiError, type Schemas } from "@/lib/api/client";
import { ApiFailure } from "@/features/account/useAccount";
import type { ProductForm } from "./useProducts";

export type Photo = Schemas["Image"];

/**
 * Photo changes are saved at once, apart from the form. They run one after the other, each on the result of the one
 * before, so quick clicks cannot overwrite each other.
 */
export function usePhotos(productId: string | null | undefined, initial: Photo[]) {
  const queryClient = useQueryClient();
  const [photos, setPhotos] = useState(initial);
  const [waiting, setWaiting] = useState(0);
  const latest = useRef(initial);
  const queue = useRef<Promise<unknown>>(Promise.resolve());

  const show = (next: Photo[]) => {
    latest.current = next;
    setPhotos(next);
    queryClient.setQueryData<ProductForm>(["admin", "product", productId], (old) => old && { ...old, images: next });
    queryClient.invalidateQueries({ queryKey: ["admin", "products"] });
  };

  const run = (action: (current: Photo[]) => Promise<Photo[]>): Promise<void> => {
    setWaiting((n) => n + 1);
    const result = queue.current
      .then(async () => show(await action(latest.current)))
      .finally(() => setWaiting((n) => n - 1));
    queue.current = result.catch(() => undefined);
    return result;
  };

  const id = productId ?? "";
  return {
    photos,
    busy: waiting > 0,

    add: (file: File) =>
      run(async () => {
        const { data, error } = await browserApi().POST("/api/v1/admin/products/{id}/images", {
          params: { path: { id } },
          body: { file: "" },
          bodySerializer: () => {
            const form = new FormData();
            form.append("file", file);
            return form;
          },
        });
        if (!data) throw new ApiFailure(error as ApiError);
        return data;
      }),

    arrange: (change: (current: Photo[]) => Photo[]) =>
      run(async (current) => {
        const { data, error } = await browserApi().PUT("/api/v1/admin/products/{id}/images", {
          params: { path: { id } },
          body: change(current).map(({ id, colourId, alt }) => ({ id, colourId, alt })),
        });
        if (!data) throw new ApiFailure(error as ApiError);
        return data;
      }),

    remove: (imageId: string) =>
      run(async () => {
        const { data, error } = await browserApi().DELETE("/api/v1/admin/products/{id}/images/{imageId}", {
          params: { path: { id, imageId } },
        });
        if (!data) throw new ApiFailure(error as ApiError);
        return data;
      }),

    /** After someone else changed the photos. */
    reload: () =>
      run(async () => {
        const { data, error } = await browserApi().GET("/api/v1/admin/products/{id}", { params: { path: { id } } });
        if (!data) throw new ApiFailure(error as ApiError);
        return data.images ?? [];
      }),
  };
}
