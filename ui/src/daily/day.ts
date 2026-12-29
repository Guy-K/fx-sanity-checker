import { z } from "zod";
import { formatDate } from "../shared/format";

/** The first day with European Central Bank reference rates. */
export const FIRST_DAY = "1999-01-04";

const isoDate = z.iso.date();

/** Days are ISO dates, such as 2026-12-18, which sort as text. The service counts them in UTC. */
export function todayUtc(now: Date): string {
  return now.toISOString().slice(0, 10);
}

export function addDays(day: string, days: number): string {
  const date = new Date(day);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

/** Why there can be no rates for the day, in the same cases as the service. */
export function dayProblem(day: string, today: string): string | undefined {
  if (!isoDate.safeParse(day).success) {
    return "Choose a day";
  }
  if (day < FIRST_DAY) {
    return `The first rates are from ${formatDate(FIRST_DAY)}`;
  }
  return day > today ? "Choose today or an earlier day" : undefined;
}

/** Gives the last day with rates, up to and including the asked day. */
export type PublishedOn = (day: string) => Promise<string>;

/** The last day with rates before this one, which has rates itself. */
export function previousDayWithRates(day: string, publishedOn: PublishedOn): Promise<string> {
  return publishedOn(addDays(day, -1));
}

/** The first day with rates after this one. The caller knows that `newest` is later and has them. */
export async function nextDayWithRates(
  day: string,
  newest: string,
  publishedOn: PublishedOn,
): Promise<string> {
  let next = addDays(day, 1);
  // Weekends never have rates, so only a holiday costs an extra call.
  while (next < newest && (isWeekend(next) || (await publishedOn(next)) !== next)) {
    next = addDays(next, 1);
  }
  return next;
}

function isWeekend(day: string): boolean {
  return new Date(day).getUTCDay() % 6 === 0;
}
