import type { ComponentProps, ReactNode } from "react";
import { findingGlyphs } from "@/components/brand/glyphs";
import { ui } from "@/content/id";
import type { FindingType } from "@/lib/api/adapters";
import { cn } from "@/lib/cn";

/** Finding types: monochrome chip, identity comes from glyph and label. */
export function TypeTag({ type, selected = false }: { type: FindingType; selected?: boolean }) {
  const Icon = findingGlyphs[type];
  return (
    <span
      className={cn(
        "inline-flex items-center gap-[6px] rounded-chip border bg-surface-2 px-[8px] py-[3px] text-micro font-medium whitespace-nowrap text-text",
        selected ? "border-accent" : "border-transparent",
      )}
    >
      <Icon />
      {ui.findingType[type]}
      {selected ? <span className="sr-only">(dipilih)</span> : null}
    </span>
  );
}

const tones = {
  neutral: "border-line text-text-2",
  ok: "border-ok text-ok",
  warn: "border-warn text-warn",
  danger: "border-danger text-danger",
  accent: "border-accent text-accent",
} as const;

export type Tone = keyof typeof tones;

export function StatusPill({ tone = "neutral", children }: { tone?: Tone; children: ReactNode }) {
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-pill border px-[10px] py-[2px] text-micro whitespace-nowrap",
        tones[tone],
      )}
    >
      {children}
    </span>
  );
}

const dots = {
  neutral: "bg-text-2",
  ok: "bg-ok",
  warn: "bg-warn",
  danger: "bg-danger",
  accent: "bg-accent",
} as const;

/** Colour is never the only signal: the label is required. */
export function StatusDot({ tone = "neutral", children }: { tone?: Tone; children: ReactNode }) {
  return (
    <span className="inline-flex items-center gap-[7px] text-meta">
      <span aria-hidden="true" className={cn("size-[7px] shrink-0 rounded-pill", dots[tone])} />
      {children}
    </span>
  );
}

export function Meter({
  value,
  max,
  label,
  valueText,
}: {
  value: number;
  max: number;
  label: string;
  valueText: string;
}) {
  const ratio = max > 0 ? Math.min(1, Math.max(0, value / max)) : 0;
  return (
    <div className="flex min-w-0 flex-col gap-s1">
      <div className="flex justify-between gap-s2 text-micro text-text-2">
        <span>{label}</span>
        <span className="tnum">{valueText}</span>
      </div>
      <div
        role="meter"
        aria-label={label}
        aria-valuemin={0}
        aria-valuemax={max}
        aria-valuenow={value}
        aria-valuetext={valueText}
        className="h-[3px] overflow-hidden bg-surface-2"
      >
        <div
          className="h-full origin-left bg-accent [transition:scale_var(--t-ui)]"
          style={{ scale: `${ratio} 1` }}
        />
      </div>
    </div>
  );
}

export function Table({
  caption,
  children,
  ...props
}: ComponentProps<"table"> & { caption: string }) {
  return (
    <div className="overflow-x-auto border border-line">
      <table className="tnum w-full border-collapse text-left text-meta" {...props}>
        <caption className="sr-only">{caption}</caption>
        {children}
      </table>
    </div>
  );
}

export function Th({ className, ...props }: ComponentProps<"th">) {
  return (
    <th
      scope="col"
      className={cn("h-[34px] border-b border-line px-s2 font-medium text-text-2", className)}
      {...props}
    />
  );
}

export function Td({ className, ...props }: ComponentProps<"td">) {
  return (
    <td className={cn("h-[36px] border-b border-line px-s2 align-middle", className)} {...props} />
  );
}

export function KeyValue({ items }: { items: Array<{ label: string; value: ReactNode }> }) {
  return (
    <dl className="divide-y divide-line border-y border-line">
      {items.map((item) => (
        <div key={item.label} className="flex items-baseline justify-between gap-s4 py-s2">
          <dt className="shrink-0 text-meta text-text-2">{item.label}</dt>
          <dd className="min-w-0 text-right text-ui break-words">{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}

export function Kbd({ children }: { children: ReactNode }) {
  return (
    <kbd className="rounded-[4px] border border-line-strong px-[6px] py-px font-mono text-micro">
      {children}
    </kbd>
  );
}
