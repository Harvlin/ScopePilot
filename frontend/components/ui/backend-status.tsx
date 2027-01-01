"use client";

import { StatusDot } from "@/components/ui/data";
import { ui } from "@/content/id";
import { useBackendStatus, type BackendState } from "@/lib/backend-status";

const tone = { waking: "warn", ready: "ok", down: "danger" } as const;

export function BackendStatusView({
  status,
  elapsedSeconds,
  onRetry,
}: {
  status: BackendState;
  elapsedSeconds: number;
  onRetry?: () => void;
}) {
  return (
    <div className="flex flex-wrap items-center gap-s2">
      <span role="status">
        <StatusDot tone={tone[status]}>{ui.backend[status]}</StatusDot>
      </span>
      {status === "waking" && elapsedSeconds > 0 ? (
        <span aria-hidden="true" className="tnum font-mono text-micro text-text-2">
          {elapsedSeconds}s
        </span>
      ) : null}
      {status === "down" && onRetry ? (
        <button type="button" className="hit link text-meta" onClick={onRetry}>
          {ui.retry}
        </button>
      ) : null}
    </div>
  );
}

export function BackendStatus() {
  const { status, elapsedSeconds, retry } = useBackendStatus();
  return <BackendStatusView status={status} elapsedSeconds={elapsedSeconds} onRetry={retry} />;
}
