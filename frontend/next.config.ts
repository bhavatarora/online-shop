import type { NextConfig } from "next";

// The browser always calls /api/v1 on the same address; locally Next.js forwards it to the backend.
const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8090";

const nextConfig: NextConfig = {
  cacheComponents: true,
  partialPrefetching: true,
  experimental: {
    // The default cuts requests at 10 MB, which is less than a 10 MB photo with its form data. The backend checks the size.
    proxyClientMaxBodySize: "50mb",
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async redirects() {
    return [{ source: "/admin", destination: "/admin/orders", permanent: false }];
  },
  async rewrites() {
    return [{ source: "/api/v1/:path*", destination: `${backendUrl}/api/v1/:path*` }];
  },
};

export default nextConfig;
