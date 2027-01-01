"use client";

import { useQuery } from "@tanstack/react-query";
import type { Message } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

export function useMessages(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "messages"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/messages", { params: { path: { projectId } } }),
      ) as Promise<Message[]>,
  });
}

export function useImportChat(projectId: number) {
  return useInvalidatingMutation(
    (body: components["schemas"]["ChatImportRequest"]) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/chat/import", {
          params: { path: { projectId } },
          body,
        }),
      ),
    (ws) => [keys.resource(ws, projectId, "messages")],
  );
}
