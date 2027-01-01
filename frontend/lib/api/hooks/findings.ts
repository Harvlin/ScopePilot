"use client";

import { useQuery } from "@tanstack/react-query";
import type { Action, Finding, HiddenBill } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

type StrategyBody = components["schemas"]["StrategySelectionRequest"];

export function useFindings(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "findings"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/findings", { params: { path: { projectId } } }),
      ) as Promise<Finding[]>,
  });
}

export function useHiddenBill(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "hidden-bill"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/hidden-bill", { params: { path: { projectId } } }),
      ) as Promise<HiddenBill>,
  });
}

function afterStrategy(ws: string, projectId: number) {
  return [
    keys.resource(ws, projectId, "findings"),
    keys.resource(ws, projectId, "hidden-bill"),
    keys.resource(ws, projectId, "actions"),
  ];
}

export function useSelectStrategy(projectId: number) {
  return useInvalidatingMutation(
    ({ findingId, body }: { findingId: number; body: StrategyBody }) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/findings/{findingId}/strategy", {
          params: { path: { projectId, findingId } },
          body,
        }),
      ) as Promise<Action[]>,
    (ws) => afterStrategy(ws, projectId),
  );
}

export function useResolveFinding(projectId: number) {
  return useInvalidatingMutation(
    ({ findingId, body }: { findingId: number; body: StrategyBody }) =>
      unwrap(
        api.POST("/api/v1/findings/{findingId}/resolve", {
          params: { path: { findingId } },
          body,
        }),
      ) as Promise<Action[]>,
    (ws) => afterStrategy(ws, projectId),
  );
}
