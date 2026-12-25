import type { QuoteLimits } from "../api/schemas";
import { formatBps } from "../shared/format";

/**
 * How much of its limit a figure uses. The spread of a crossed quote is negative and uses none. The service decides whether it is `over`, so that this never
 * disagrees with the findings.
 */
export function limitUse(
  value: number,
  limit: number,
  over: boolean,
): { percent: number; text: string } {
  if (over) {
    return { percent: 100, text: `Over the limit of ${formatBps(limit)}` };
  }
  const percent = limit === 0 ? 100 : Math.max(0, Math.floor((value / limit) * 100));
  return { percent, text: `${percent}% of the limit of ${formatBps(limit)}` };
}

type AgeLimits = Pick<QuoteLimits, "maxQuoteAgeSeconds" | "maxReferenceAgeDays">;

export function ageLimits({ maxQuoteAgeSeconds, maxReferenceAgeDays }: AgeLimits): string {
  const quote =
    maxQuoteAgeSeconds % 60 === 0
      ? amount(maxQuoteAgeSeconds / 60, "minute")
      : amount(maxQuoteAgeSeconds, "second");
  const reference = amount(maxReferenceAgeDays, "day");
  return `Limits on age: ${quote} for the quote, ${reference} for the reference rate.`;
}

function amount(value: number, unit: "second" | "minute" | "day"): string {
  return new Intl.NumberFormat("en-GB", { style: "unit", unit, unitDisplay: "long" }).format(value);
}
