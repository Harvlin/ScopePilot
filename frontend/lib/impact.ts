/** Same default as the backend (`scopepilot.agent.work-hours-per-day`). */
export const WORK_HOURS_PER_DAY = 6;

/** Deterministic, mirrors ImpactCalculator: cost = hours x rate, days = ceil(hours / 6). */
export function computeImpact(hours: number, hourlyRate: number) {
  return {
    hours,
    cost: hours * hourlyRate,
    days: Math.ceil(hours / WORK_HOURS_PER_DAY),
  };
}
