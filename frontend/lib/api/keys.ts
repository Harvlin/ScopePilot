/** Query keys, all scoped to the workspace so switching codes never shows another cache. */
export const keys = {
  all: (ws: string) => ["ws", ws] as const,
  projects: (ws: string) => ["ws", ws, "projects"] as const,
  project: (ws: string, id: number) => ["ws", ws, "project", id] as const,
  resource: (ws: string, id: number, name: ProjectResource) =>
    ["ws", ws, "project", id, name] as const,
  action: (ws: string, id: number) => ["ws", ws, "action", id] as const,
  run: (ws: string, id: string) => ["ws", ws, "run", id] as const,
};

export type ProjectResource =
  | "effort-catalog"
  | "agreement-items"
  | "clarifications"
  | "milestones"
  | "reminders"
  | "messages"
  | "findings"
  | "hidden-bill"
  | "actions";
