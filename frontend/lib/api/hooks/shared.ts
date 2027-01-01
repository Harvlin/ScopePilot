"use client";

import { useSyncExternalStore } from "react";
import {
  useMutation,
  useQueryClient,
  type QueryKey,
  type UseMutationResult,
} from "@tanstack/react-query";
import type { ApiError } from "@/lib/api/errors";
import { readWorkspace, subscribeWorkspace } from "@/lib/workspace";

/** Empty string until a workspace exists (and during server rendering). */
export function useWorkspaceKey(): string {
  return useSyncExternalStore(
    subscribeWorkspace,
    () => readWorkspace() ?? "",
    () => "",
  );
}

export function useInvalidatingMutation<TInput, TOutput>(
  mutationFn: (input: TInput) => Promise<TOutput>,
  invalidates: (ws: string, input: TInput) => QueryKey[],
): UseMutationResult<TOutput, ApiError, TInput> {
  const ws = useWorkspaceKey();
  const queryClient = useQueryClient();
  return useMutation<TOutput, ApiError, TInput>({
    mutationFn,
    onSuccess: (_data, input) =>
      Promise.all(
        invalidates(ws, input).map((queryKey) => queryClient.invalidateQueries({ queryKey })),
      ),
  });
}
