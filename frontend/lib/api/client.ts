import createClient from "openapi-fetch";
import type { components, paths } from "./schema";

/*
 * The typed API client (LLD section 1: openapi-typescript and openapi-fetch). The types in schema.d.ts are
 * generated from openapi.json, which the backend tests write; run `npm run api:types` after an API change
 * (Maven does it in every build).
 *
 * - In the browser, calls go to /api/v1 on the same address; locally Next.js forwards them to the backend.
 * - Server Components call the backend directly with cache: "no-store" (LLD section 9).
 */

export type Schemas = components["schemas"];

/** For Client Components: same address as the page, so the login cookie is sent automatically. */
export function browserApi(
  fetchFn: typeof fetch = (...a) => fetch(...a),
  origin: string = typeof window === "undefined" ? "" : window.location.origin,
) {
  return createClient<paths>({ baseUrl: origin, fetch: fetchFn });
}

/** For Server Components: straight to the backend, never cached. */
export function serverApi(fetchFn: typeof fetch = (...a) => fetch(...a)) {
  return createClient<paths>({
    baseUrl: process.env.BACKEND_URL ?? "http://localhost:8090",
    fetch: (input) => fetchFn(new Request(input as Request, { cache: "no-store" })),
  });
}

/** The API's error format (LLD section 2). The UI acts on `code` only. */
export type ApiError = {
  status: number;
  code: string;
  title: string;
  requestId: string;
  fieldErrors?: { field: string; message: string }[];
  details?: unknown;
};
