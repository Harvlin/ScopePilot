import { QueryClient } from "@tanstack/react-query";
import { ApiError } from "@/lib/api/errors";

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        refetchOnWindowFocus: false,
        // Queries are idempotent GETs. Client errors will not fix themselves.
        retry: (count, error) => count < 2 && (!(error instanceof ApiError) || error.retryable),
      },
      mutations: { retry: 0 },
    },
  });
}
