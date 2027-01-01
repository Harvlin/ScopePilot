import { cn } from "@/lib/cn";

/** The ring is the agreement; the dot just outside its gap is the line that was crossed. */
export const MARK_RING_PATH = "M18.9 10.6A8 8 0 1 1 13.4 5.1";
export const MARK_DOT = { cx: 18.4, cy: 5.6, r: 2.6 };

export function BrandMark({ size = 22 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" focusable="false">
      <path
        d={MARK_RING_PATH}
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
      />
      <circle {...MARK_DOT} fill="var(--accent)" />
    </svg>
  );
}

export function Logo({ className }: { className?: string }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-[9px] font-display text-[17px] font-medium tracking-[-0.02em]",
        className,
      )}
      translate="no"
    >
      <BrandMark />
      ScopePilot
    </span>
  );
}
