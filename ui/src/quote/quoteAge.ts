const MINUTE_MS = 60_000;
const HOUR_MS = 60 * MINUTE_MS;
const DAY_MS = 24 * HOUR_MS;

const relative = new Intl.RelativeTimeFormat("en-GB");

/** How long ago the quote was made, such as "3 minutes ago". Undefined when the time is unreadable. */
export function quoteAge(time: Date, now: Date): string | undefined {
  const difference = time.getTime() - now.getTime();
  if (Number.isNaN(difference)) {
    return undefined;
  }
  const size = Math.abs(difference);
  if (size < MINUTE_MS) {
    return difference > 0 ? "in less than a minute" : "less than a minute ago";
  }
  if (size < HOUR_MS) {
    return relative.format(Math.trunc(difference / MINUTE_MS), "minute");
  }
  return size < DAY_MS
    ? relative.format(Math.trunc(difference / HOUR_MS), "hour")
    : relative.format(Math.trunc(difference / DAY_MS), "day");
}
