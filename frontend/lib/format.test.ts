import { describe, expect, it } from "vitest";
import {
  formatDateWIB,
  formatDays,
  formatHours,
  formatIDR,
  formatRelative,
  parseApiDate,
} from "@/lib/format";

const plain = (value: string) => value.replace(/\u00a0/g, " ");

describe("formatIDR", () => {
  it.each([
    [0, "Rp0"],
    [150_000, "Rp150.000"],
    [1_250_000_000, "Rp1.250.000.000"],
    [1234.6, "Rp1.235"],
  ])("formats %d", (value, expected) => expect(formatIDR(value)).toBe(expected));

  it("keeps the sign of negative amounts", () => {
    expect(formatIDR(-5000)).toBe("-Rp5.000");
  });
});

describe("formatHours and formatDays", () => {
  it("uses a comma decimal", () => {
    expect(plain(formatHours(6))).toBe("6 jam");
    expect(plain(formatHours(1.5))).toBe("1,5 jam");
    expect(plain(formatHours(0))).toBe("0 jam");
    expect(plain(formatHours(1.005))).toBe("1,01 jam");
    expect(plain(formatDays(4))).toBe("4 hari");
  });
});

describe("WIB dates", () => {
  it("treats zone-less backend timestamps as WIB", () => {
    expect(formatDateWIB("2027-01-15T14:30:00")).toBe("15 Jan 2027, 14.30 WIB");
  });

  it("converts UTC instants across midnight into WIB", () => {
    expect(formatDateWIB("2027-01-14T17:30:00Z")).toBe("15 Jan 2027, 00.30 WIB");
  });

  it("keeps date-only values on their calendar day", () => {
    expect(parseApiDate("2027-01-15").toISOString()).toBe("2027-01-15T05:00:00.000Z");
  });
});

describe("formatRelative", () => {
  const now = new Date("2026-12-31T12:00:00+07:00");
  it("describes past, future and the present", () => {
    expect(formatRelative("2026-12-31T10:00:00", now)).toBe("2 jam yang lalu");
    expect(formatRelative("2027-01-03T12:00:00", now)).toBe("dalam 3 hari");
    expect(formatRelative("2026-12-31T11:59:50", now)).toBe("baru saja");
  });
});
