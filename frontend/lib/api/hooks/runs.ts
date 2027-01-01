"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import type { AgentRun, RunStatus, TraceStep } from "@/lib/api/adapters";
import { api, unwrap } from "@/lib/api/client";
import { ApiError } from "@/lib/api/errors";
import { useInvalidatingMutation, useWorkspaceKey } from "@/lib/api/hooks/shared";
import { keys } from "@/lib/api/keys";
import type { components } from "@/lib/api/schema";
import { streamRun } from "@/lib/api/sse";

type Schemas = components["schemas"];

export function useStartRun(projectId: number) {
  return useInvalidatingMutation(
    (body: Schemas["AgentRunStartRequest"]) =>
      unwrap(
        api.POST("/api/v1/projects/{projectId}/runs", { params: { path: { projectId } }, body }),
      ) as Promise<AgentRun>,
    () => [],
  );
}

export function useResumeRun() {
  return useInvalidatingMutation(
    ({ runId, body }: { runId: string; body: Schemas["AgentRunResumeRequest"] }) =>
      unwrap(
        api.POST("/api/v1/runs/{runId}/resume", { params: { path: { runId } }, body }),
      ) as Promise<AgentRun>,
    (ws, { runId }) => [keys.run(ws, runId)],
  );
}

export function pollRunSteps(runId: string, afterSequence: number) {
  return unwrap(
    api.POST("/api/v1/runs/{runId}/step", {
      params: { path: { runId }, query: { afterSequence } },
    }),
  ) as Promise<{ run: AgentRun; steps: TraceStep[] }>;
}

export function useRunExport(runId: string | undefined) {
  const ws = useWorkspaceKey();
  return useQuery({
    queryKey: keys.run(ws, runId ?? "none"),
    enabled: Boolean(runId),
    queryFn: () =>
      unwrap(api.GET("/api/v1/runs/{runId}/export", { params: { path: { runId: runId! } } })),
  });
}

interface StreamState {
  runId: string | undefined;
  steps: TraceStep[];
  status: RunStatus | undefined;
  error: ApiError | undefined;
}

const emptyStream = (runId: string | undefined): StreamState => ({
  runId,
  steps: [],
  status: runId ? "RUNNING" : undefined,
  error: undefined,
});

/**
 * Live trace of one run. After answering a question, call `reconnect()` to continue
 * from the last received sequence.
 */
export function useRunStream(projectId: number, runId: string | undefined) {
  const ws = useWorkspaceKey();
  const queryClient = useQueryClient();
  const [state, setState] = useState<StreamState>(() => emptyStream(undefined));
  const [attempt, setAttempt] = useState(0);
  const received = useRef({ runId: "", sequence: -1 });

  useEffect(() => {
    if (!runId) return;
    const controller = new AbortController();
    if (received.current.runId !== runId) received.current = { runId, sequence: -1 };
    const update = (change: (previous: StreamState) => Partial<StreamState>) =>
      setState((previous) => {
        const base = previous.runId === runId ? previous : emptyStream(runId);
        return { ...base, ...change(base) };
      });

    streamRun({
      runId,
      afterSequence: received.current.sequence,
      signal: controller.signal,
      onStep: (step) => {
        received.current.sequence = step.sequenceNo;
        update((previous) => ({ steps: [...previous.steps, step] }));
      },
      onStatus: (status) => {
        update(() => ({ status }));
        if (status === "COMPLETED") {
          void queryClient.invalidateQueries({ queryKey: keys.project(ws, projectId) });
        }
      },
      poll: pollRunSteps,
    }).catch((error: unknown) => {
      if (controller.signal.aborted) return;
      update(() => ({ error: error instanceof ApiError ? error : ApiError.network(error) }));
    });
    return () => controller.abort();
  }, [runId, attempt, projectId, queryClient, ws]);

  const reconnect = useCallback(() => {
    setState((previous) => ({ ...previous, status: "RUNNING", error: undefined }));
    setAttempt((value) => value + 1);
  }, []);

  const current = state.runId === runId ? state : emptyStream(runId);
  return { steps: current.steps, status: current.status, error: current.error, reconnect };
}
