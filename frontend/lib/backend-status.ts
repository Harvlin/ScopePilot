"use client";

import { useEffect, useSyncExternalStore } from "react";
import { API_BASE_URL, apiFetch } from "@/lib/api/transport";

export type BackendState = "waking" | "ready" | "down";

export interface BackendStatus {
  status: BackendState;
  elapsedSeconds: number;
}

const GIVE_UP_MS = 60_000;
const initial: BackendStatus = { status: "waking", elapsedSeconds: 0 };

let snapshot = initial;
let running = false;
const listeners = new Set<() => void>();

function publish(next: BackendStatus) {
  snapshot = next;
  listeners.forEach((listener) => listener());
}

export async function probe(): Promise<void> {
  if (running) return;
  running = true;
  const startedAt = Date.now();
  const elapsed = () => Math.round((Date.now() - startedAt) / 1000);
  publish(initial);
  const ticker = setInterval(() => publish({ status: "waking", elapsedSeconds: elapsed() }), 1000);
  let delay = 1000;
  let healthy = false;
  while (!healthy && Date.now() - startedAt < GIVE_UP_MS) {
    try {
      const response = await apiFetch(`${API_BASE_URL}/actuator/health`, {
        signal: AbortSignal.timeout(10_000),
      });
      healthy = response.ok;
    } catch {
      // Sleeping or unreachable: try again.
    }
    if (!healthy) {
      const remaining = GIVE_UP_MS - (Date.now() - startedAt);
      if (remaining > 0) await new Promise((done) => setTimeout(done, Math.min(delay, remaining)));
      delay = Math.min(delay * 2, 8000);
    }
  }
  clearInterval(ticker);
  publish({ status: healthy ? "ready" : "down", elapsedSeconds: elapsed() });
  running = false;
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useBackendStatus(): BackendStatus & { retry: () => void } {
  const state = useSyncExternalStore(
    subscribe,
    () => snapshot,
    () => initial,
  );
  useEffect(() => {
    if (snapshot.status !== "ready") void probe();
  }, []);
  return { ...state, retry: () => void probe() };
}
