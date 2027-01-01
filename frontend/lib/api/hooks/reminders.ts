"use client";

import { useQuery } from "@tanstack/react-query";
import type { Reminder } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";

export function useReminders(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "reminders"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/reminders", { params: { path: { projectId } } }),
      ) as Promise<Reminder[]>,
  });
}
