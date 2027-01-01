import { describe, expect, it } from "vitest";
import { ACCENT_RGB, FINAL_RGB, charStyle, type Rgb } from "@/lib/reveal";

const ghost: Rgb = [0, 0, 0];
const at = (p: number, index: number) => charStyle(p, 0.35, index, 10, ghost);

describe("charStyle", () => {
  it("hides every character at p = 0", () => {
    for (let index = 0; index < 10; index += 1) {
      expect(at(0, index)).toEqual({ color: ghost, alpha: 0, blur: 8 });
    }
  });

  it("is mid-wave at p = .5: early letters final, late ones still hidden", () => {
    expect(at(0.5, 0)).toEqual({ color: FINAL_RGB, alpha: 1, blur: 0 });
    expect(at(0.5, 9).alpha).toBe(0);
    const front = at(0.5, 5);
    expect(front.alpha).toBe(1);
    expect(front.color[2]).toBeGreaterThan(0);
    expect(front.color).not.toEqual(FINAL_RGB);
  });

  it("ends entirely white at p = 1", () => {
    for (let index = 0; index < 10; index += 1) {
      expect(at(1, index)).toEqual({ color: FINAL_RGB, alpha: 1, blur: 0 });
    }
  });

  it("passes through the accent on the way", () => {
    expect(charStyle((0.7 * 0.35) / 1.35, 0.35, 0, 10, ghost).color).toEqual(ACCENT_RGB);
  });
});
