import type { RunStatus, TraceStep } from "@/lib/api/adapters";
import { ApiError } from "@/lib/api/errors";
import { API_BASE_URL, apiFetch } from "@/lib/api/transport";
import { ensureWorkspace } from "@/lib/workspace";

export interface SseEvent {
  event: string;
  data: string;
  id: string | undefined;
}

export interface SseState {
  buffer: string;
  event: string;
  data: string[];
  lastEventId: string | undefined;
}

export const initialSseState: SseState = {
  buffer: "",
  event: "",
  data: [],
  lastEventId: undefined,
};

/** Pure incremental parser: feed it any slice of the stream, keep the returned state. */
export function parseSseChunk(
  state: SseState,
  chunk: string,
): { state: SseState; events: SseEvent[] } {
  let { event, lastEventId } = state;
  let data = [...state.data];
  const events: SseEvent[] = [];
  let buffer = state.buffer + chunk;
  // A trailing CR may be the first half of CRLF; decide when more arrives.
  const heldCr = buffer.endsWith("\r");
  if (heldCr) buffer = buffer.slice(0, -1);
  const lines = buffer.split(/\r\n|\r|\n/);
  const rest = lines.pop() ?? "";

  for (const line of lines) {
    if (line === "") {
      if (data.length) {
        events.push({ event: event || "message", data: data.join("\n"), id: lastEventId });
      }
      event = "";
      data = [];
      continue;
    }
    if (line.startsWith(":")) continue;
    const colon = line.indexOf(":");
    const field = colon === -1 ? line : line.slice(0, colon);
    let value = colon === -1 ? "" : line.slice(colon + 1);
    if (value.startsWith(" ")) value = value.slice(1);
    if (field === "event") event = value;
    else if (field === "data") data.push(value);
    else if (field === "id" && !value.includes("\0")) lastEventId = value;
  }

  return {
    state: { buffer: heldCr ? `${rest}\r` : rest, event, data, lastEventId },
    events,
  };
}

export interface StreamRunOptions {
  runId: string;
  afterSequence?: number;
  signal?: AbortSignal;
  onStep: (step: TraceStep) => void;
  /** Called once when the run pauses or ends; the stream closes afterwards. */
  onStatus: (status: RunStatus) => void;
  /** Polling fallback used when streaming keeps failing. */
  poll: (
    runId: string,
    afterSequence: number,
  ) => Promise<{ run: { status: RunStatus }; steps: TraceStep[] }>;
  wait?: (ms: number, signal?: AbortSignal) => Promise<void>;
}

const MAX_RECONNECTS = 5;
const POLL_INTERVAL_MS = 2000;
const STOPPED: RunStatus[] = ["WAITING_FOR_USER", "COMPLETED", "FAILED"];

function sleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    const timer = setTimeout(resolve, ms);
    signal?.addEventListener("abort", () => {
      clearTimeout(timer);
      resolve();
    });
  });
}

export async function streamRun({
  runId,
  afterSequence = -1,
  signal,
  onStep,
  onStatus,
  poll,
  wait = sleep,
}: StreamRunOptions): Promise<void> {
  let last = afterSequence;
  let failures = 0;

  const accept = (step: TraceStep) => {
    if (step.sequenceNo <= last) return;
    last = step.sequenceNo;
    onStep(step);
  };

  while (!signal?.aborted && failures <= MAX_RECONNECTS) {
    let parser = initialSseState;
    try {
      const headers: Record<string, string> = {
        Accept: "text/event-stream",
        "X-Workspace-Key": ensureWorkspace(),
      };
      if (last >= 0) headers["Last-Event-ID"] = `${runId}:${last}`;
      const response = await apiFetch(
        `${API_BASE_URL}/api/v1/runs/${encodeURIComponent(runId)}/stream?afterSequence=${last}`,
        { headers, signal },
      );
      if (!response.ok || !response.body) {
        throw ApiError.fromResponse(response, await response.json().catch(() => null));
      }
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      for (;;) {
        const { value, done } = await reader.read();
        if (done) break;
        const parsed = parseSseChunk(parser, decoder.decode(value, { stream: true }));
        parser = parsed.state;
        for (const message of parsed.events) {
          if (message.event === "trace-step") {
            accept(JSON.parse(message.data) as TraceStep);
            failures = 0;
          } else if (message.event === "run-status") {
            onStatus(message.data.replace(/"/g, "") as RunStatus);
            return;
          }
        }
      }
    } catch (error) {
      if (signal?.aborted) return;
      if (error instanceof ApiError && !error.retryable) throw error;
    }
    failures += 1;
    if (failures <= MAX_RECONNECTS) await wait(Math.min(1000 * 2 ** (failures - 1), 8000), signal);
  }

  while (!signal?.aborted) {
    const { run, steps } = await poll(runId, last);
    steps.forEach(accept);
    if (STOPPED.includes(run.status)) {
      onStatus(run.status);
      return;
    }
    await wait(POLL_INTERVAL_MS, signal);
  }
}
