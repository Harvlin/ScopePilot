"use client";

import { useEffect, useRef, useSyncExternalStore } from "react";

const REDUCED = "(prefers-reduced-motion: reduce)";

export function prefersReducedMotion(): boolean {
  return window.matchMedia(REDUCED).matches;
}

export function useReducedMotion(): boolean {
  return useSyncExternalStore(
    (listener) => {
      const query = window.matchMedia(REDUCED);
      query.addEventListener("change", listener);
      return () => query.removeEventListener("change", listener);
    },
    prefersReducedMotion,
    () => false,
  );
}

let cached = { width: 0, height: 0 };

/**
 * The viewport height used by scroll math. It only changes when the width does,
 * so a collapsing mobile toolbar never moves the pinned statement.
 */
export function viewportHeight(): number {
  if (window.innerWidth !== cached.width) {
    cached = { width: window.innerWidth, height: window.innerHeight };
  }
  return cached.height;
}

/** Runs `onFrame` on mount, scroll and resize, at most once per animation frame. */
export function useScrollFrame(onFrame: (scrollY: number, height: number) => void): void {
  const callback = useRef(onFrame);
  useEffect(() => {
    callback.current = onFrame;
  });
  useEffect(() => {
    let frame = 0;
    const run = () => {
      frame = 0;
      callback.current(window.scrollY, viewportHeight());
    };
    const schedule = () => {
      frame ||= requestAnimationFrame(run);
    };
    schedule();
    window.addEventListener("scroll", schedule, { passive: true });
    window.addEventListener("resize", schedule);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener("scroll", schedule);
      window.removeEventListener("resize", schedule);
    };
  }, []);
}
