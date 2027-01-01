import type { NextConfig } from "next";

const isProduction = process.env.NODE_ENV === "production";
// The kit is a development reference. ENABLE_KIT=1 allows screenshot QA against a production build.
const includeKit = !isProduction || process.env.ENABLE_KIT === "1";

const apiOrigin = new URL(process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080").origin;

// Next injects inline bootstrap scripts; a nonce would force every page to render dynamically.
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${isProduction ? "" : " 'unsafe-eval'"}`,
  "style-src 'self' 'unsafe-inline'",
  `img-src 'self' data: ${apiOrigin}`,
  "font-src 'self'",
  `connect-src 'self' ${apiOrigin}${isProduction ? "" : " ws:"}`,
  "worker-src 'self'",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const nextConfig: NextConfig = {
  poweredByHeader: false,
  devIndicators: false,
  pageExtensions: includeKit ? ["tsx", "ts", "dev.tsx"] : ["tsx", "ts"],
  images: { formats: ["image/avif", "image/webp"] },
  // The umbrella barrel would otherwise ship every primitive wherever one is used.
  experimental: { optimizePackageImports: ["radix-ui"] },
  turbopack: { root: import.meta.dirname },
  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          { key: "Content-Security-Policy", value: csp },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=()" },
        ],
      },
    ];
  },
};

export default nextConfig;
