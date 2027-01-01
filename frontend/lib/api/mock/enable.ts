export const API_MODE = process.env.NEXT_PUBLIC_API_MODE === "mock" ? "mock" : "live";

let ready: Promise<unknown> | null = null;

export function ensureMocking(): Promise<unknown> {
  // Tests install their own MSW server; only the browser needs the worker.
  if (API_MODE !== "mock" || typeof window === "undefined") return Promise.resolve();
  ready ??= import("@/lib/api/mock/browser").then(({ worker }) =>
    worker.start({ onUnhandledRequest: "bypass", quiet: true }),
  );
  return ready;
}
