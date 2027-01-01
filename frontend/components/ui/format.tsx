"use client";

import { useSyncExternalStore } from "react";
import { formatDateWIB, formatHours, formatIDR, formatRelative, parseApiDate } from "@/lib/format";
import { cn } from "@/lib/cn";

export function Money({ value, className }: { value: number; className?: string }) {
  return <span className={cn("tnum", className)}>{formatIDR(value)}</span>;
}

export function Hours({ value, className }: { value: number; className?: string }) {
  return <span className={cn("tnum", className)}>{formatHours(value)}</span>;
}

const noSubscription = () => () => {};

export function Dt({ value, className }: { value: string; className?: string }) {
  // Relative time depends on "now", so it is only added after hydration.
  const title = useSyncExternalStore(
    noSubscription,
    () => formatRelative(value),
    () => undefined,
  );
  return (
    <time
      dateTime={parseApiDate(value).toISOString()}
      title={title}
      className={cn("tnum", className)}
    >
      {formatDateWIB(value)}
    </time>
  );
}
