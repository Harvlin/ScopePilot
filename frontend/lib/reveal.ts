export type Rgb = [number, number, number];

export const ACCENT_RGB: Rgb = [0, 153, 255];
export const FINAL_RGB: Rgb = [255, 255, 255];

export const clamp = (value: number, min = 0, max = 1) => Math.min(max, Math.max(min, value));

export const mix = (a: Rgb, b: Rgb, t: number): Rgb =>
  a.map((channel, index) => channel + (b[index]! - channel) * t) as Rgb;

export interface CharStyle {
  color: Rgb;
  alpha: number;
  blur: number;
}

/**
 * Ported from Halden: invisible, then a blurred ghost, then accent, then final.
 * `p` is overall progress; `spread` is how much neighbouring characters overlap.
 */
export function charStyle(
  p: number,
  spread: number,
  index: number,
  count: number,
  ghost: Rgb,
): CharStyle {
  const t = clamp((p * (1 + spread) - index / count) / spread);
  if (t <= 0) return { color: ghost, alpha: 0, blur: 8 };
  if (t < 0.35) {
    const k = t / 0.35;
    return { color: ghost, alpha: k, blur: 8 - 6.5 * k };
  }
  if (t < 0.7) {
    const k = (t - 0.35) / 0.35;
    return { color: mix(ghost, ACCENT_RGB, k), alpha: 1, blur: 1.5 * (1 - k) };
  }
  return {
    color: mix(ACCENT_RGB, FINAL_RGB, clamp((t - 0.7) / 0.3)),
    alpha: 1,
    blur: 0,
  };
}

const painted = new WeakMap<HTMLElement, number>();

/** Writes character styles under `root` directly, never through React state. */
export function paint(root: HTMLElement, p: number, spread: number, ghost: Rgb): void {
  if (painted.get(root) === p) return;
  painted.set(root, p);
  const chars = root.querySelectorAll<HTMLElement>("[data-ch]");
  chars.forEach((char, index) => {
    const { color, alpha, blur } = charStyle(p, spread, index, chars.length, ghost);
    char.style.color = `rgba(${color.map(Math.round).join(",")},${alpha})`;
    char.style.filter = blur > 0.05 ? `blur(${blur.toFixed(2)}px)` : "none";
  });
}
