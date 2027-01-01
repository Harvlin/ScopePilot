import createClient from "openapi-fetch";
import type { paths } from "@/lib/api/schema";
import { ApiError } from "@/lib/api/errors";
import { API_BASE_URL, apiFetch } from "@/lib/api/transport";
import { ensureWorkspace } from "@/lib/workspace";

export const api = createClient<paths>({ baseUrl: API_BASE_URL, fetch: apiFetch });

export function workspaceHeaders(): Record<string, string> {
  return { "X-Workspace-Key": ensureWorkspace(), "Accept-Language": "id" };
}

api.use({
  onRequest({ request }) {
    for (const [name, value] of Object.entries(workspaceHeaders())) {
      // A caller validating a pasted code sets the header itself.
      if (!request.headers.has(name)) request.headers.set(name, value);
    }
    return request;
  },
});

export async function unwrap<T>(
  call: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<T> {
  let result: { data?: T; error?: unknown; response: Response };
  try {
    result = await call;
  } catch (cause) {
    throw ApiError.network(cause);
  }
  if (!result.response.ok) throw ApiError.fromResponse(result.response, result.error);
  return result.data as T;
}
