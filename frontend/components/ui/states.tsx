"use client";

import { useEffect, useState, type ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { CopyButton } from "@/components/ui/copy-button";
import { AmbiguousGlyph } from "@/components/brand/glyphs";
import { ui } from "@/content/id";
import { ApiError } from "@/lib/api/errors";
import { cn } from "@/lib/cn";

/** Size the pieces to mimic the final layout. */
export function Skeleton({ className }: { className?: string }) {
  return <span aria-hidden="true" className={cn("skeleton block rounded-chip", className)} />;
}

export function SkeletonList({ rows = 3 }: { rows?: number }) {
  return (
    <div role="status" className="divide-y divide-line border-y border-line">
      <span className="sr-only">{ui.loading}</span>
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="flex items-center gap-s3 py-s3">
          <Skeleton className="size-[24px]" />
          <div className="flex min-w-0 flex-1 flex-col gap-s1">
            <Skeleton className="h-[12px] w-2/5" />
            <Skeleton className="h-[10px] w-4/5" />
          </div>
          <Skeleton className="h-[20px] w-[72px] rounded-pill" />
        </div>
      ))}
    </div>
  );
}

function StateFrame({
  title,
  description,
  icon,
  children,
}: {
  title: string;
  description: string;
  icon: ReactNode;
  children: ReactNode;
}) {
  return (
    <div className="flex flex-col items-start gap-s2 border border-line p-s5">
      <span className="text-text-2">{icon}</span>
      <h2 className="text-title">{title}</h2>
      <p className="max-w-[60ch] text-ui text-text-2">{description}</p>
      <div className="mt-s2 flex flex-wrap gap-s2">{children}</div>
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action: ReactNode;
}) {
  return (
    <StateFrame title={title} description={description} icon={<AmbiguousGlyph size={24} />}>
      {action}
    </StateFrame>
  );
}

function useCountdown(seconds: number | undefined) {
  const [left, setLeft] = useState(seconds ?? 0);
  useEffect(() => {
    if (left <= 0) return;
    const timer = setTimeout(() => setLeft((value) => value - 1), 1000);
    return () => clearTimeout(timer);
  }, [left]);
  return left;
}

export function ErrorState({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const apiError = error instanceof ApiError ? error : ApiError.network(error);
  const wait = useCountdown(apiError.retryAfter);
  return (
    <div role="alert">
      <StateFrame
        title={title}
        description={apiError.message}
        icon={<span aria-hidden="true" className="block size-[9px] rounded-pill bg-danger" />}
      >
        <Button onClick={onRetry} disabled={wait > 0}>
          <span className="tnum">{wait > 0 ? ui.retryIn(wait) : ui.retry}</span>
        </Button>
        <CopyButton value={apiError.toSupportText()} label={ui.copyDetail} />
      </StateFrame>
    </div>
  );
}
