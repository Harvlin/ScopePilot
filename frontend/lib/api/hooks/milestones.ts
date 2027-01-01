"use client";

import { useQuery } from "@tanstack/react-query";
import type { Milestone } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

export function useMilestones(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "milestones"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/milestones", { params: { path: { projectId } } }),
      ) as Promise<Milestone[]>,
  });
}

export function useUpdateMilestoneStatus(projectId: number) {
  return useInvalidatingMutation(
    ({
      milestoneId,
      body,
    }: {
      milestoneId: number;
      body: components["schemas"]["PaymentMilestoneStatusRequest"];
    }) =>
      unwrap(
        api.PATCH("/api/v1/projects/{projectId}/milestones/{milestoneId}/status", {
          params: { path: { projectId, milestoneId } },
          body,
        }),
      ) as Promise<Milestone>,
    (ws) => [keys.resource(ws, projectId, "milestones"), keys.resource(ws, projectId, "reminders")],
  );
}
