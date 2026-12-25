import type { DailyRates } from "../api/schemas";
import { currencyName } from "../shared/format";

// Never an exponent, which JavaScript writes for a very small number. Give it the number as text, so
// that it keeps the digits that were received.
const plain = new Intl.NumberFormat("en-US", { useGrouping: false, maximumSignificantDigits: 21 });

/** A spreadsheet of all rates of a day. No currency name has a comma or a quote to escape. */
export function ratesCsv({ base, date, rates }: DailyRates): { name: string; text: string } {
  const rows = Object.entries(rates)
    .sort(([a], [b]) => (a < b ? -1 : 1))
    .map(([code, rate]) => [date, base, code, currencyName(code), plain.format(`${rate}`)]);
  const lines = [["date", "base", "currency", "name", "rate"], ...rows];
  return {
    name: `fx-rates-${base}-${date}.csv`,
    // Excel reads the file as UTF-8 only when it starts with this mark.
    text: `\uFEFF${lines.map((line) => `${line.join(",")}\r\n`).join("")}`,
  };
}
