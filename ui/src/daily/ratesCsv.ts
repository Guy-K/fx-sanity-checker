import type { DailyRates } from "../api/schemas";
import { currencyName } from "../shared/format";

// Never an exponent, which JavaScript writes for a very small number. Give it the number as text, so
// that it keeps the digits that were received.
const plain = new Intl.NumberFormat("en-US", { useGrouping: false, maximumSignificantDigits: 21 });

/** The name in plain ASCII, because Excel garbles anything else in a CSV. */
function plainName(code: string): string {
  return currencyName(code).normalize("NFD").replace(/\p{M}/gu, "").replaceAll("–", "-");
}

/** A spreadsheet of all rates of a day. No currency name has a comma or a quote to escape. */
export function ratesCsv({ base, date, rates }: DailyRates): { name: string; text: string } {
  const rows = Object.entries(rates)
    .sort(([a], [b]) => (a < b ? -1 : 1))
    .map(([code, rate]) => [date, base, code, plainName(code), plain.format(`${rate}`)]);
  const lines = [["date", "base", "currency", "name", "rate"], ...rows];
  return {
    name: `fx-rates-${base}-${date}.csv`,
    text: lines.map((line) => `${line.join(",")}\r\n`).join(""),
  };
}
