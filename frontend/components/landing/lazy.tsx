"use client";

import dynamic from "next/dynamic";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { Skeleton } from "@/components/ui/states";

/** Mounts children only once the reader is within a screen of them. */
function NearViewport({ fallback, children }: { fallback: ReactNode; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  const [near, setNear] = useState(false);
  useEffect(() => {
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry!.isIntersecting) return;
        setNear(true);
        observer.disconnect();
      },
      { rootMargin: "100% 0px" },
    );
    observer.observe(ref.current!);
    return () => observer.disconnect();
  }, []);
  return <div ref={ref}>{near ? children : fallback}</div>;
}

// Placeholders match the loaded heights so nothing shifts.
const replayFallback = <Skeleton className="h-[640px] w-full" />;
const simulatorFallback = <Skeleton className="h-[220px] w-full" />;

const TraceReplay = dynamic(() => import("@/components/landing/trace-replay"), {
  ssr: false,
  loading: () => replayFallback,
});
const ApprovalSimulator = dynamic(() => import("@/components/landing/approval-simulator"), {
  ssr: false,
  loading: () => simulatorFallback,
});

export const LazyReplay = () => (
  <NearViewport fallback={replayFallback}>
    <TraceReplay />
  </NearViewport>
);

export const LazySimulator = () => (
  <NearViewport fallback={simulatorFallback}>
    <ApprovalSimulator />
  </NearViewport>
);
