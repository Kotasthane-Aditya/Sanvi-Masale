import type { NextConfig } from "next";

// STATIC_EXPORT=1 builds plain files for the store server to hand out (see the Dockerfile at the
// repository root), with the admin and warehouse portals under /admin and /warehouse.
const nextConfig: NextConfig = {
  reactStrictMode: true,
  poweredByHeader: false,
  output: process.env.STATIC_EXPORT === "1" ? "export" : "standalone",
  basePath: process.env.NEXT_PUBLIC_BASE_PATH || "",
};

export default nextConfig;
