"use client";

import { useRef } from "react";
import { SplitText, plainText } from "@/components/landing/split-text";
import { statement } from "@/content/landing";
import { prefersReducedMotion, useScrollFrame } from "@/lib/motion";
import { clamp, paint, type Rgb } from "@/lib/reveal";

const GHOST: Rgb = [0, 0, 0];

export function Statement() {
  const ref = useRef<HTMLParagraphElement>(null);

  useScrollFrame((scrollY, height) => {
    const node = ref.current;
    if (!node || prefersReducedMotion()) return;
    const q = scrollY / height;
    const s = clamp((q - 0.69) / 0.74);
    node.style.transform = `translateY(${(0.205 * (1 - s) ** 2 * height).toFixed(1)}px)`;
    paint(node, clamp((q - 0.56) / 2.03), 0.16, GHOST);
  });

  return (
    <section
      id="statement"
      className="pointer-events-none relative motion-safe:-mt-[31svh] motion-safe:h-[306svh] motion-reduce:py-s9"
    >
      <div className="px-gutter motion-safe:sticky motion-safe:top-0 motion-safe:h-[100svh]">
        <p
          ref={ref}
          className="reveal inset-x-gutter text-center font-display text-[23px] leading-[1.2] font-medium tracking-[-0.03em] motion-safe:absolute motion-safe:top-[41.5svh] max-[819px]:mx-auto max-[819px]:max-w-[15em] min-[820px]:text-[clamp(22px,2.8vw,42px)] min-[820px]:whitespace-nowrap"
        >
          <span className="sr-only">{statement.map(plainText).join(" ")}</span>
          <SplitText lines={statement} />
        </p>
      </div>
    </section>
  );
}
