import type { components } from "@/lib/api/schema";

/*
 * The spec marks every response property optional and none nullable.
 * These adapters are the single place that corrects it (BACKEND_GAPS.md).
 */
type Schemas = components["schemas"];
type Model<K extends keyof Schemas, Nullable extends keyof Schemas[K] = never> = {
  [P in keyof Required<Schemas[K]>]: P extends Nullable
    ? Required<Schemas[K]>[P] | null
    : Required<Schemas[K]>[P];
};

export type Project = Model<"ProjectResponse">;
export type CatalogItem = Model<"EffortCatalogItemResponse", "workType">;
export type AgreementItem = Model<"AgreementItemResponse", "revisionsUsed">;
export type Clarification = Model<"AgreementClarificationResponse">;
export type Milestone = Model<"PaymentMilestoneResponse", "paidDate">;
export type Message = Model<"MessageResponse", "sourceId">;
export type Finding = Model<
  "FindingResponse",
  "resolvedStrategy" | "commitmentResponseOption" | "firstCrossingMessageId"
>;
export type HiddenBill = Omit<Model<"HiddenBillResponse">, "breakdownByType"> & {
  breakdownByType: Array<Model<"TypeBreakdown">>;
};
export type Action = Model<
  "ActionResponse",
  "payloadHash" | "tokenExpiresAt" | "approvedAt" | "waMeUrl" | "errorMessage"
>;
export type Reminder = Model<"ReminderResponse">;
export type AgentRun = Model<"AgentRunResponse", "partialReason" | "errorMessage">;
export type TraceStep = Model<"TraceStepResponse">;

export type FindingType = Finding["type"];
export type ActionTier = Action["tier"];
export type RunStatus = AgentRun["status"];
export type RunPhase = TraceStep["phase"];

export function parseJsonObject(raw: string | null | undefined): Record<string, unknown> {
  try {
    const value: unknown = JSON.parse(raw ?? "");
    return value && typeof value === "object" && !Array.isArray(value)
      ? (value as Record<string, unknown>)
      : {};
  } catch {
    return {};
  }
}
