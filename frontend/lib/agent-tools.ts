import type { ActionTier } from "@/lib/api/adapters";

/** Tier of every tool in the backend registry (AgentToolSet.java). */
export const TOOL_TIERS = {
  parse_document: "T0",
  extract_agreement: "T0",
  read_chat_window: "T0",
  triage_candidates: "T0",
  query_ledger: "T0",
  match_clauses: "T0",
  estimate_impact: "T0",
  ask_user: "T0",
  update_ledger: "T1",
  draft_change_order: "T1",
  draft_message: "T1",
  schedule_reminder: "T1",
  send_email: "T2",
  finalize_change_order: "T2",
} as const satisfies Record<string, ActionTier>;

export function toolTier(tool: string): ActionTier {
  return (TOOL_TIERS as Record<string, ActionTier>)[tool] ?? "T0";
}
