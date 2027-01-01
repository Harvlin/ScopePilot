import { describe, expect, it } from "vitest";
import { generateCode, parseCode } from "@/lib/workspace";

describe("workspace codes", () => {
  it("generates a 25 character Crockford code that round-trips", () => {
    const code = generateCode();
    expect(code).toMatch(/^SP(-[0-9A-HJKMNP-TV-Z]{5}){5}$/);
    expect(parseCode(code)).toBe(code);
    expect(generateCode()).not.toBe(code);
  });

  it("tolerates lowercase, spaces, missing dashes and lookalike letters", () => {
    const canonical = "SP-01100-ABCDE-FGHJK-MNPQR-STVWX";
    expect(parseCode("  sp 01100 abcde fghjk mnpqr stvwx ")).toBe(canonical);
    expect(parseCode("SP01100ABCDEFGHJKMNPQRSTVWX")).toBe(canonical);
    expect(parseCode("oilooabcdefghjkmnpqrstvwx")).toBe(canonical);
  });

  it("keeps a body that itself starts with SP", () => {
    expect(parseCode("SPAAA".repeat(5))).toBe(`SP${"-SPAAA".repeat(5)}`);
  });

  it.each(["", "SP-123", "SP-UUUUU-ABCDE-FGHJK-MNPQR-STVWX", "x".repeat(40)])("rejects %j", (bad) =>
    expect(parseCode(bad)).toBeNull(),
  );
});
