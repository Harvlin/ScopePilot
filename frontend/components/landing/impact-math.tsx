"use client";

import { useState } from "react";
import { Field, Input } from "@/components/ui/field";
import { bento } from "@/content/landing";
import { formatDays, formatHours, formatIDR } from "@/lib/format";
import { computeImpact } from "@/lib/impact";

// Values arrive as props so the fixture JSON stays out of the client bundle.
export function ImpactMath({
  initialHours,
  hourlyRate,
}: {
  initialHours: number;
  hourlyRate: number;
}) {
  const [value, setValue] = useState(String(initialHours));
  const hours = Math.max(0, Number(value.replace(",", ".")) || 0);
  const impact = computeImpact(hours, hourlyRate);
  return (
    <div className="flex flex-col gap-s3">
      <Field label={bento.math.hours}>
        <Input
          name="hours"
          inputMode="decimal"
          autoComplete="off"
          value={value}
          onChange={(event) => setValue(event.target.value)}
          className="tnum max-w-[120px]"
        />
      </Field>
      <output className="block">
        <span className="tnum block text-ui text-text-2">
          {formatHours(hours)} x {formatIDR(hourlyRate)} =
        </span>
        <span className="tnum block font-display text-[34px] leading-[1.15] tracking-[-0.04em] break-all">
          {formatIDR(impact.cost)}
        </span>
        <span className="block text-meta text-text-2">
          {bento.math.shift(formatDays(impact.days))}
        </span>
      </output>
    </div>
  );
}
