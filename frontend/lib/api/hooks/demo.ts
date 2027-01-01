"use client";

import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";

export function useSeedDemo() {
  return useInvalidatingMutation(
    () => unwrap(api.POST("/api/v1/demo/seed")),
    (ws) => [keys.all(ws)],
  );
}

export function useResetDemo() {
  return useInvalidatingMutation(
    () => unwrap(api.POST("/api/v1/demo/reset")),
    (ws) => [keys.all(ws)],
  );
}
