"use client";

import { useEffect, useRef } from "react";
import { clamp, type Rgb } from "@/lib/reveal";
import { prefersReducedMotion, viewportHeight } from "@/lib/motion";

// Halden's bowl glow: a 96x60 canvas, upscaled so it stays soft.
const N = 48;
const E = 0.72;
const RND = 0.25;
const Q = [0, 0.03, 0.08, 0.18, 0.4, 0.66, 0.87, 1.15, 1.43, 1.8];
const TIP = [0.3, 0.45, 0.65, 0.8, 0.95, 1.05, 1.05, 1.1, 1.3, 2.4];
const HALF = [0.34, 0.38, 0.38, 0.38, 0.38, 0.46, 0.66, 0.9, 1.6, 3];
const SOFT = [0.22, 0.26, 0.22, 0.22, 0.19, 0.16, 0.13, 0.1, 0.1, 0.1];
const OUT: Rgb = [0, 0, 0];
const RIM: Rgb = [0, 15, 26];
const CORE: Rgb = [0, 54, 89];
const INITIAL = { tip: -0.3, half: 0.3, soft: 0.1 };

type Shape = typeof INITIAL;

const lerp = (a: number, b: number, t: number) => a + (b - a) * t;
const smooth = (t: number) => (t <= 0 ? 0 : t >= 1 ? 1 : t * t * (3 - 2 * t));

function table(values: number[], q: number): number {
  if (q <= Q[0]!) return values[0]!;
  for (let i = 1; i < Q.length; i += 1) {
    if (q <= Q[i]!) return lerp(values[i - 1]!, values[i]!, (q - Q[i - 1]!) / (Q[i]! - Q[i - 1]!));
  }
  return values.at(-1)!;
}

function createPainter(canvas: HTMLCanvasElement) {
  const context = canvas.getContext("2d");
  if (!context) return () => {};
  const { width, height } = canvas;
  const image = context.createImageData(width, height);
  const edgeX = new Float32Array(N);
  const edgeY = new Float32Array(N);

  return (shape: Shape, time: number) => {
    const aspect = window.innerWidth / viewportHeight();
    const tip = shape.tip + Math.sin(time * 0.00033 + 1.3) * 0.02;
    const tipDepth = Math.max(0.05, tip);
    const half = (shape.half + Math.sin(time * 0.0005) * 0.015) * aspect;
    for (let j = 0; j < N; j += 1) {
      const y = -0.3 + ((tip + 0.3) * j) / (N - 1);
      edgeY[j] = y;
      edgeX[j] = half * Math.pow(Math.max(0, 1 - y / tipDepth), E);
    }
    const columns = Math.ceil(width / 2);
    for (let y = 0; y < height; y += 1) {
      const py = (y + 0.5) / height;
      const wall = py < tip ? half * Math.pow(1 - py / tipDepth, E) : 0;
      // The bowl is mirrored, so compute one half and copy it across.
      for (let x = 0; x < columns; x += 1) {
        const px = Math.abs(((x + 0.5) / width - 0.5) * aspect);
        let nearest = 1e9;
        for (let j = 0; j < N - 1; j += 1) {
          const ax = edgeX[j]!;
          const ay = edgeY[j]!;
          const bx = edgeX[j + 1]! - ax;
          const by = edgeY[j + 1]! - ay;
          const length = bx * bx + by * by;
          let k = length > 0 ? ((px - ax) * bx + (py - ay) * by) / length : 0;
          k = k < 0 ? 0 : k > 1 ? 1 : k;
          const dx = px - ax - k * bx;
          const dy = py - ay - k * by;
          const squared = dx * dx + dy * dy;
          if (squared < nearest) nearest = squared;
        }
        const inside = py < tip && px < wall;
        const distance = (inside ? -Math.sqrt(nearest) : Math.sqrt(nearest)) - RND;
        const g = 1 - smooth((distance + shape.soft) / (2 * shape.soft));
        // No per-pixel arrays: this runs thousands of times a frame.
        const from = g < 0.38 ? OUT : RIM;
        const to = g < 0.38 ? RIM : CORE;
        const t = smooth(g < 0.38 ? g / 0.38 : (g - 0.38) / 0.62);
        for (const column of [x, width - 1 - x]) {
          const offset = (y * width + column) * 4;
          image.data[offset] = from[0] + (to[0] - from[0]) * t;
          image.data[offset + 1] = from[1] + (to[1] - from[1]) * t;
          image.data[offset + 2] = from[2] + (to[2] - from[2]) * t;
          image.data[offset + 3] = 255;
        }
      }
    }
    context.putImageData(image, 0, 0);
  };
}

export function GlowBowl() {
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const draw = createPainter(ref.current!);

    if (prefersReducedMotion()) {
      draw({ tip: TIP[0]!, half: HALF[0]!, soft: SOFT[0]! }, 0);
      return;
    }

    const frameGap = window.matchMedia("(pointer: coarse)").matches ? 1000 / 30 : 0;
    const current = { ...INITIAL };
    let start: number | null = null;
    let lastDraw = 0;
    let frame = 0;

    const tick = (time: number) => {
      frame = 0;
      start ??= time;
      if (time - lastDraw >= frameGap - 2) {
        lastDraw = time;
        const elapsed = (time - start) / 1000;
        const intro = smooth(clamp((elapsed - 0.25) / 1.05));
        const q = window.scrollY / viewportHeight();
        const target = {
          tip: lerp(INITIAL.tip, table(TIP, q), intro),
          half: lerp(INITIAL.half, table(HALF, q), intro),
          soft: lerp(INITIAL.soft, table(SOFT, q), intro),
        };
        let gap = 0;
        for (const key of ["tip", "half", "soft"] as const) {
          current[key] =
            intro < 1 ? target[key] : current[key] + (target[key] - current[key]) * 0.12;
          gap = Math.max(gap, Math.abs(target[key] - current[key]));
        }
        draw(current, time);
        // Past the hero the canvas is covered: settle, then stop until the user returns.
        if (q > 2.2 && intro === 1 && gap < 0.01) return;
      }
      frame = requestAnimationFrame(tick);
    };

    const wake = () => {
      if (!frame && !document.hidden) frame = requestAnimationFrame(tick);
    };
    const onVisibility = () => {
      if (document.hidden) {
        cancelAnimationFrame(frame);
        frame = 0;
      } else wake();
    };
    wake();
    window.addEventListener("scroll", wake, { passive: true });
    window.addEventListener("resize", wake);
    document.addEventListener("visibilitychange", onVisibility);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener("scroll", wake);
      window.removeEventListener("resize", wake);
      document.removeEventListener("visibilitychange", onVisibility);
    };
  }, []);

  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0">
      <canvas ref={ref} width={96} height={60} className="block h-full w-full" />
    </div>
  );
}
