"use client";

import { useQuery } from "@tanstack/react-query";
import type { Project } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";

export function listProjects(headers?: Record<string, string>) {
  return unwrap(api.GET("/api/v1/projects", { headers })) as Promise<Project[]>;
}

export function useProjects() {
  const ws = useWorkspaceKey();
  return useQuery({ queryKey: keys.projects(ws), queryFn: () => listProjects() });
}

export function useProject(id: number) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.project(ws, id),
    queryFn: () =>
      unwrap(api.GET("/api/v1/projects/{id}", { params: { path: { id } } })) as Promise<Project>,
  });
}

export function useCreateProject() {
  return useInvalidatingMutation(
    (body: components["schemas"]["ProjectCreateRequest"]) =>
      unwrap(api.POST("/api/v1/projects", { body })) as Promise<Project>,
    (ws) => [keys.projects(ws)],
  );
}

export function useDeleteProject() {
  return useInvalidatingMutation(
    (id: number) => unwrap(api.DELETE("/api/v1/projects/{id}", { params: { path: { id } } })),
    (ws) => [keys.projects(ws)],
  );
}
