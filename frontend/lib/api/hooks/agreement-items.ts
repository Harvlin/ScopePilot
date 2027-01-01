"use client";

import { useQuery } from "@tanstack/react-query";
import type { AgreementItem, Clarification } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

type Schemas = components["schemas"];

export function useAgreementItems(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "agreement-items"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/agreement-items", {
          params: { path: { projectId } },
        }),
      ) as Promise<AgreementItem[]>,
  });
}

export function useClarifications(projectId: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.resource(ws, projectId, "clarifications"),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/projects/{projectId}/agreement-items/clarifications", {
          params: { path: { projectId } },
        }),
      ) as Promise<Clarification[]>,
  });
}

function agreementKeys(ws: string, projectId: number) {
  return [
    keys.resource(ws, projectId, "agreement-items"),
    keys.resource(ws, projectId, "clarifications"),
  ];
}

export function useCreateAgreementItem(projectId: number) {
  return useInvalidatingMutation(
    (body: Schemas["AgreementItemCreateRequest"]) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/agreement-items", {
          params: { path: { projectId } },
          body,
        }),
      ) as Promise<AgreementItem>,
    (ws) => agreementKeys(ws, projectId),
  );
}

export function useUpdateAgreementItem(projectId: number) {
  return useInvalidatingMutation(
    ({ itemId, body }: { itemId: number; body: Schemas["AgreementItemUpdateRequest"] }) =>
      unwrap(
        api.PUT("/api/v1/projects/{projectId}/agreement-items/{itemId}", {
          params: { path: { projectId, itemId } },
          body,
        }),
      ) as Promise<AgreementItem>,
    (ws) => agreementKeys(ws, projectId),
  );
}

export function useResolveClarification(projectId: number) {
  return useInvalidatingMutation(
    ({ itemId, answer }: { itemId: number; answer: string }) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/agreement-items/{itemId}/resolve", {
          params: { path: { projectId, itemId } },
          body: { answer },
        }),
      ) as Promise<AgreementItem>,
    (ws) => agreementKeys(ws, projectId),
  );
}

export function useIngestAgreement(projectId: number) {
  return useInvalidatingMutation(
    (body: Schemas["AgreementIngestionRequest"]) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/agreements/ingest", {
          params: { path: { projectId } },
          body,
        }),
      ),
    (ws) => agreementKeys(ws, projectId),
  );
}

export function useIngestAgreementPdf(projectId: number) {
  return useInvalidatingMutation(
    (file: File) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/agreements/ingest-pdf", {
          params: { path: { projectId } },
          body: { file: file.name },
          bodySerializer: () => {
            const form = new FormData();
            form.set("file", file);
            return form;
          },
        }),
      ),
    (ws) => agreementKeys(ws, projectId),
  );
}
