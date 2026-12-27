import createClient, { type Middleware } from "openapi-fetch";
import type { components, paths } from "./schema";

/*
 * The typed API client (openapi-typescript and openapi-fetch). The types in schema.d.ts are
 * generated from openapi.json, which the backend tests write; run `npm run api:types` after an API change
 * (Maven does it in every build).
 *
 * - In the browser, calls go to /api/v1 on the same address; locally Next.js forwards them to the backend.
 *   Changes carry the CSRF header X-XSRF-TOKEN, copied from the cookie XSRF-TOKEN.
 * - Server Components call the backend directly with cache: "no-store".
 */

export type Schemas = components["schemas"];

/** The API's error format. The UI acts on `code` only. */
export type ApiError = {
  status: number;
  code: string;
  title: string;
  requestId: string;
  fieldErrors?: { field: string; message: string }[];
  details?: unknown;
};

export function readCookie(cookies: string, name: string): string | undefined {
  for (const part of cookies.split(";")) {
    const [key, ...rest] = part.trim().split("=");
    if (key === name) return decodeURIComponent(rest.join("="));
  }
  return undefined;
}

const SAFE_METHODS = ["GET", "HEAD", "OPTIONS"];

export function csrfMiddleware(getCookies: () => string): Middleware {
  return {
    onRequest({ request }) {
      if (!SAFE_METHODS.includes(request.method)) {
        const token = readCookie(getCookies(), "XSRF-TOKEN");
        if (token) request.headers.set("X-XSRF-TOKEN", token);
      }
      return request;
    },
  };
}

export const loginUrl = (returnTo: string) => `/login?returnTo=${encodeURIComponent(returnTo)}`;

/** Straight to Google (or the test login) and back, for actions that need a recent login. */
export const googleUrl = (returnTo: string) => `/api/v1/auth/google?returnTo=${encodeURIComponent(returnTo)}`;

export function loginRedirectMiddleware(currentPath: () => string, go: (url: string) => void): Middleware {
  return {
    async onResponse({ response }) {
      if (response.status === 401 || response.status === 403) {
        const body = (await response.clone().json().catch(() => null)) as ApiError | null;
        if (body?.code === "LOGIN_REQUIRED") go(loginUrl(currentPath()));
        if (body?.code === "RECENT_LOGIN_REQUIRED") go(googleUrl(currentPath()));
      }
      return response;
    },
  };
}

/** For Client Components: same address as the page, so the login cookie is sent automatically. */
export function browserApi(
  fetchFn: typeof fetch = (...a) => fetch(...a),
  origin: string = typeof window === "undefined" ? "" : window.location.origin,
  toLogin = true,
) {
  const client = createClient<paths>({ baseUrl: origin, fetch: fetchFn });
  if (typeof document !== "undefined") {
    client.use(csrfMiddleware(() => document.cookie));
    if (toLogin) {
      client.use(
        loginRedirectMiddleware(
          () => window.location.pathname + window.location.search,
          (url) => window.location.assign(url),
        ),
      );
    }
  }
  return client;
}

/** For reads in the background of public pages: an ended login must not send the visitor to the login page. */
export const quietBrowserApi = () => browserApi(undefined, undefined, false);

export function serverApi(fetchFn: typeof fetch = (...a) => fetch(...a), shopHost?: string | null) {
  return createClient<paths>({
    baseUrl: process.env.BACKEND_URL ?? "http://localhost:8090",
    fetch: (input) => {
      const request = new Request(input as Request, { cache: "no-store" });
      if (shopHost) request.headers.set("X-Shop-Host", shopHost);
      return fetchFn(request);
    },
  });
}
