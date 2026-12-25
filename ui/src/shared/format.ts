const LOCALE = "en-GB";

const rates = new Intl.NumberFormat(LOCALE, { maximumSignificantDigits: 8 });
const basisPoints = new Intl.NumberFormat(LOCALE, { maximumFractionDigits: 2 });
const dates = new Intl.DateTimeFormat(LOCALE, { dateStyle: "long", timeZone: "UTC" });
const currencies = new Intl.DisplayNames(LOCALE, { type: "currency" });

export function formatRate(rate: number): string {
  return rates.format(rate);
}

export function formatBps(bps: number): string {
  return basisPoints.format(bps);
}

/** Writes an ISO date, such as 2026-12-04, as 4 December 2026. */
export function formatDate(date: string): string {
  return dates.format(new Date(date));
}

/** The English name, or the code itself when there is none. */
export function currencyName(code: string): string {
  return currencies.of(code) ?? code;
}
