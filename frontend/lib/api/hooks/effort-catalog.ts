"use client";

import { useQuery } from "@tanstack/react-query";
import type { CatalogItem } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

type CatalogBody = components["schemas"]["EffortCatalogItemRequest"];

export function useEffortCatalog(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "effort-catalog"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/effort-catalog", {
          params: { path: { projectId } },
        }),
      ) as Promise<CatalogItem[]>,
  });
}

export function useSaveCatalogItem(projectId: number) {
  return useInvalidatingMutation(
    ({ itemId, body }: { itemId?: number; body: CatalogBody }) =>
      unwrap(
        itemId === undefined
          ? api.POST("/api/v1/projects/{projectId}/effort-catalog", {
              params: { path: { projectId } },
              body,
            })
          : api.PUT("/api/v1/projects/{projectId}/effort-catalog/{itemId}", {
              params: { path: { projectId, itemId } },
              body,
            }),
      ) as Promise<CatalogItem>,
    (ws) => [keys.resource(ws, projectId, "effort-catalog")],
  );
}

export function useDeleteCatalogItem(projectId: number) {
  return useInvalidatingMutation(
    (itemId: number) =>
      unwrap(
        api.DELETE("/api/v1/projects/{projectId}/effort-catalog/{itemId}", {
          params: { path: { projectId, itemId } },
        }),
      ),
    (ws) => [keys.resource(ws, projectId, "effort-catalog")],
  );
}
