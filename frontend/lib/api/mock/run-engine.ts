import type { AgentRun, RunStatus, TraceStep } from "@/lib/api/adapters";
import {
  COMPLETION_TAIL_MS,
  afterQuestion,
  beforeQuestion,
  type ScriptStep,
} from "@/fixtures/run-script";

const MAX_BUDGET = 25;

export interface MockRun {
  runId: string;
  projectId: number;
  goal: string;
  startedAt: number;
  resumedAt: number | null;
}

interface Timed {
  step: ScriptStep;
  sequenceNo: number;
  at: number;
}

// State is derived from elapsed time, so streaming and polling always agree.
function timeline(run: MockRun): Timed[] {
  const first = beforeQuestion.map((step, index) => ({
    step,
    sequenceNo: index + 1,
    at: run.startedAt + step.atMs,
  }));
  if (run.resumedAt === null) return first;
  return first.concat(
    afterQuestion.map((step, index) => ({
      step,
      sequenceNo: beforeQuestion.length + index + 1,
      at: run.resumedAt! + step.atMs,
    })),
  );
}

export function stepsAt(run: MockRun, now: number, afterSequence = -1): TraceStep[] {
  return timeline(run)
    .filter((item) => item.at <= now && item.sequenceNo > afterSequence)
    .map(({ step, sequenceNo }, index) => ({
      id: sequenceNo,
      runId: run.runId,
      phase: step.phase,
      sequenceNo,
      tool: step.tool,
      args: JSON.stringify(step.args),
      resultSummary: step.resultSummary,
      reasoning: step.reasoning,
      durationMs: step.durationMs,
      remainingBudget: MAX_BUDGET - (Math.max(afterSequence, 0) + index + 1),
    }));
}

export function statusAt(run: MockRun, now: number): RunStatus {
  const items = timeline(run);
  const last = items.at(-1)!;
  if (run.resumedAt === null) return now >= last.at ? "WAITING_FOR_USER" : "RUNNING";
  return now >= last.at + COMPLETION_TAIL_MS ? "COMPLETED" : "RUNNING";
}

/** Milliseconds until the next step or status change, or null once stopped. */
export function msUntilNextChange(run: MockRun, now: number): number | null {
  const items = timeline(run);
  const next = items.find((item) => item.at > now);
  if (next) return next.at - now;
  if (run.resumedAt === null) return null;
  const done = items.at(-1)!.at + COMPLETION_TAIL_MS;
  return done > now ? done - now : null;
}

export function toAgentRun(run: MockRun, now: number): AgentRun {
  const steps = stepsAt(run, now);
  const phase = steps.at(-1)?.phase ?? "TRIAGE";
  const totalDurationMs = steps.reduce((sum, step) => sum + step.durationMs, 0);
  return {
    runId: run.runId,
    projectId: run.projectId,
    goal: run.goal,
    status: statusAt(run, now),
    currentPhase: phase,
    phase,
    investigationStepCount: steps.filter((step) => step.phase !== "IMPACT_AND_ACTION").length,
    actionStepCount: steps.filter((step) => step.phase === "IMPACT_AND_ACTION").length,
    totalStepCount: steps.length,
    maxBudget: MAX_BUDGET,
    usedBudget: steps.length,
    remainingBudget: MAX_BUDGET - steps.length,
    partialResult: false,
    partialReason: null,
    promptTokens: steps.length * 640,
    outputTokens: steps.length * 120,
    totalTokens: steps.length * 760,
    totalDurationMs,
    createdAt: new Date(run.startedAt).toISOString(),
    updatedAt: new Date(now).toISOString(),
    errorMessage: null,
    disclaimer: "Estimate only, not legal advice.",
  };
}
