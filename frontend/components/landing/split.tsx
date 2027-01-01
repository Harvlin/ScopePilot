"use client";

import { useRef, useState, type ReactNode } from "react";
import { SplitText } from "@/components/landing/split-text";
import { split } from "@/content/landing";
import { prefersReducedMotion, useScrollFrame } from "@/lib/motion";
import { clamp, paint, type Rgb } from "@/lib/reveal";
import { cn } from "@/lib/cn";

const GHOST: Rgb = [60, 70, 82];

/** The surface panel: heading reveals as it rises, then the row, while the console settles. */
export function Split({ children }: { children: ReactNode }) {
  const section = useRef<HTMLElement>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  const visual = useRef<HTMLDivElement>(null);
  const [rowShown, setRowShown] = useState(false);

  useScrollFrame((_, height) => {
    if (prefersReducedMotion()) return;
    const top = section.current!.getBoundingClientRect().top;
    const p2 = clamp((0.8 - top / height) / 0.65);
    paint(heading.current!, p2, 0.35, GHOST);
    setRowShown(p2 > 0.92);
    visual.current!.style.scale = (1.08 - clamp(1 - top / height) * 0.08).toFixed(4);
  });

  return (
    <section
      ref={section}
      id="replay"
      className="relative z-10 grid bg-surface min-[1024px]:min-h-[100svh] min-[1024px]:grid-cols-[58.3%_41.7%]"
    >
      <div className="relative min-w-0 pl-gutter before:absolute before:inset-y-0 before:left-gutter before:w-px before:bg-line">
        <h2
          ref={heading}
          aria-label={split.heading}
          className="reveal max-w-[14em] pt-[16svh] pr-s4 pl-[6.2vw] text-[clamp(32px,3.15vw,48px)] leading-[1.08] tracking-[-0.035em] min-[1024px]:pt-[21svh]"
        >
          <SplitText lines={[[split.heading]]} />
        </h2>
        <div
          className={cn(
            "mt-[6.4svh] grid gap-s4 border-t border-line pt-[3svh] pr-[6vw] pb-s7 pl-[6.2vw] min-[1200px]:grid-cols-[minmax(0,1fr)_minmax(0,1.05fr)]",
            "[transition:opacity_.9s_var(--ease),translate_.9s_var(--ease)] motion-reduce:translate-y-0! motion-reduce:opacity-100!",
            rowShown ? "translate-y-0 opacity-100" : "translate-y-[14px] opacity-0",
          )}
        >
          <h3 className="text-[clamp(17px,1.4vw,21px)]">{split.rowTitle}</h3>
          <p className="max-w-[34em] text-base text-text-2">{split.rowText}</p>
        </div>
      </div>
      <div className="min-w-0 overflow-hidden border-line px-[max(20px,2vw)] py-s6 max-[1023px]:border-t min-[1024px]:flex min-[1024px]:items-center min-[1024px]:border-l min-[1024px]:pt-[96px]">
        <figure ref={visual} className="w-full min-w-0 origin-[50%_60%]">
          {children}
          <figcaption className="mt-s2 text-micro text-text-2">{split.caption}</figcaption>
        </figure>
      </div>
    </section>
  );
}
