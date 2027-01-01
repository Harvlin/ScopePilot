"use client";

import { useQuery } from "@tanstack/react-query";
import type { Action } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

type Schemas = components["schemas"];

export function useActions(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "actions"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/actions", { params: { path: { projectId } } }),
      ) as Promise<Action[]>,
  });
}

export function useAction(actionId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.action(ws, actionId),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/actions/{actionId}", { params: { path: { actionId } } }),
      ) as Promise<Action>,
  });
}

// Nothing here is optimistic: T2 state only changes once the server says so.
function actionKeys(ws: string, projectId: number, actionId?: number) {
  return [
    keys.resource(ws, projectId, "actions"),
    keys.resource(ws, projectId, "reminders"),
    ...(actionId === undefined ? [] : [keys.action(ws, actionId)]),
  ];
}

export function useCreateAction(projectId: number) {
  return useInvalidatingMutation(
    ({ findingId, body }: { findingId: number; body: Schemas["ActionCreateRequest"] }) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/findings/{findingId}/actions", {
          params: { path: { projectId, findingId } },
          body,
        }),
      ) as Promise<Action>,
    (ws) => actionKeys(ws, projectId),
  );
}

export function useUpdateDraft(projectId: number) {
  return useInvalidatingMutation(
    ({ actionId, draftContent }: { actionId: number; draftContent: string }) =>
      unwrap(
        api.PUT("/api/v1/actions/{actionId}", {
          params: { path: { actionId } },
          body: { draftContent },
        }),
      ) as Promise<Action>,
    (ws, { actionId }) => actionKeys(ws, projectId, actionId),
  );
}

export function useApproveAction(projectId: number) {
  return useInvalidatingMutation(
    (actionId: number) =>
      unwrap(api.POST("/api/v1/actions/{actionId}/approve", { params: { path: { actionId } } })),
    (ws, actionId) => actionKeys(ws, projectId, actionId),
  );
}

export function useRejectAction(projectId: number) {
  return useInvalidatingMutation(
    (actionId: number) =>
      unwrap(
        api.POST("/api/v1/actions/{actionId}/reject", { params: { path: { actionId } } }),
      ) as Promise<Action>,
    (ws, actionId) => actionKeys(ws, projectId, actionId),
  );
}

export function useExecuteAction(projectId: number) {
  return useInvalidatingMutation(
    ({ actionId, body }: { actionId: number; body?: Schemas["ActionExecuteRequest"] }) =>
      unwrap(
        api.POST("/api/v1/actions/{actionId}/execute", {
          params: { path: { actionId } },
          body,
        }),
      ),
    (ws, { actionId }) => [
      ...actionKeys(ws, projectId, actionId),
      keys.resource(ws, projectId, "agreement-items"),
    ],
  );
}

export function downloadChangeOrderPdf(actionId: number): Promise<Blob> {
  return unwrap(
    api.GET("/api/v1/actions/{actionId}/change-order.pdf", {
      params: { path: { actionId } },
      parseAs: "blob",
    }),
  ) as Promise<unknown> as Promise<Blob>;
}
