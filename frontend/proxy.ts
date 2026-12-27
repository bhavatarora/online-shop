import { NextResponse, type NextRequest } from "next/server";

/**
 * React's streaming adds this one fixed inline script to the part of each page that Next.js prepares ahead, where no
 * nonce can be; it only notes a time. If a new React version changes it, only that note is blocked.
 */
const STREAMING_MARKER = "'sha256-7mu4H06fwDCjmnxxr/xNHyuQC6pLTHr4M2E4jXw5WZs='";

/**
 * Carries the visitor's website address to the backend for every page and API call, so the right shop is chosen even
 * when Next.js talks to the backend as a server. A browser cannot choose another shop with this header: it is always
 * replaced with the address the visitor actually opened. Pages also get a Content Security Policy that lets scripts
 * come only from this site, and inline scripts only with the nonce of this request (or the fixed marker above).
 */
export function proxy(request: NextRequest) {
  const headers = new Headers(request.headers);
  const host = request.headers.get("host");
  if (host) headers.set("x-shop-host", host);

  if (request.nextUrl.pathname.startsWith("/api/")) {
    return NextResponse.next({ request: { headers } });
  }

  const nonce = Buffer.from(crypto.randomUUID()).toString("base64");
  const dev = process.env.NODE_ENV === "development";
  const policy = [
    "default-src 'self'",
    // Development needs eval for fast refresh; production never does.
    `script-src 'self' 'nonce-${nonce}' ${STREAMING_MARKER}${dev ? " 'unsafe-eval'" : ""}`,
    // Style attributes are harmless and used by React and the font loader.
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: blob:",
    "font-src 'self'",
    // Development reloads changed code over a WebSocket.
    `connect-src 'self'${dev ? " ws:" : ""}`,
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
  ].join("; ");

  headers.set("x-nonce", nonce);
  headers.set("Content-Security-Policy", policy);
  const response = NextResponse.next({ request: { headers } });
  response.headers.set("Content-Security-Policy", policy);
  response.headers.set("X-Frame-Options", "DENY");
  response.headers.set("X-Content-Type-Options", "nosniff");
  response.headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
  return response;
}

export const config = {
  matcher: [
    {
      // The API answers come from the backend and only need the forwarded host; built files and images need neither.
      source: "/((?!_next/static|_next/image|icons/|logo.svg|icon.svg|apple-icon.png|favicon.ico).*)",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
  ],
};
