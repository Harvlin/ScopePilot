import { ensureMocking } from "@/lib/api/mock/enable";

export const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");

/** fetch that waits for the mock worker in mock mode. */
export async function apiFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  await ensureMocking();
  return fetch(input, init);
}
