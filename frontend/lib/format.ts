const WIB = "Asia/Jakarta";

const rupiah = new Intl.NumberFormat("id-ID", {
  style: "currency",
  currency: "IDR",
  maximumFractionDigits: 0,
  minimumFractionDigits: 0,
});
const decimal = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 2 });
const dateParts = new Intl.DateTimeFormat("id-ID", {
  day: "numeric",
  month: "short",
  year: "numeric",
  timeZone: WIB,
});
const timeParts = new Intl.DateTimeFormat("id-ID", {
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
  timeZone: WIB,
});
const relative = new Intl.RelativeTimeFormat("id-ID", { numeric: "auto" });

/** "Rp150.000" without the non-breaking space Intl inserts after the symbol. */
export function formatIDR(value: number): string {
  return rupiah.format(value || 0).replace(/\s/g, "");
}

export function formatNumber(value: number): string {
  return decimal.format(value || 0);
}

export function formatHours(hours: number): string {
  return `${formatNumber(hours)}\u00a0jam`;
}

export function formatDays(days: number): string {
  return `${formatNumber(days)}\u00a0hari`;
}

/**
 * The backend sends LocalDateTime without a zone ("2026-12-10T10:00:00"); those are WIB.
 * Date-only strings are pinned to midday so they never shift across a day boundary.
 */
export function parseApiDate(value: string | Date): Date {
  if (value instanceof Date) return value;
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return new Date(`${value}T12:00:00+07:00`);
  const hasZone = /(Z|[+-]\d{2}:?\d{2})$/.test(value);
  return new Date(hasZone ? value : `${value}+07:00`);
}

export function formatDate(value: string | Date): string {
  return dateParts.format(parseApiDate(value));
}

export function formatTime(value: string | Date): string {
  return timeParts.format(parseApiDate(value)).replace(":", ".");
}

export function formatDateWIB(value: string | Date): string {
  return `${formatDate(value)}, ${formatTime(value)} WIB`;
}

const UNITS: Array<[Intl.RelativeTimeFormatUnit, number]> = [
  ["year", 31_536_000],
  ["month", 2_592_000],
  ["day", 86_400],
  ["hour", 3_600],
  ["minute", 60],
];

export function formatRelative(value: string | Date, now: Date = new Date()): string {
  const seconds = Math.round((parseApiDate(value).getTime() - now.getTime()) / 1000);
  for (const [unit, size] of UNITS) {
    if (Math.abs(seconds) >= size) return relative.format(Math.trunc(seconds / size), unit);
  }
  return "baru saja";
}

export function formatDuration(ms: number): string {
  return ms < 1000
    ? `${Math.round(ms)}\u00a0ms`
    : `${formatNumber(Math.round(ms / 100) / 10)}\u00a0dtk`;
}
