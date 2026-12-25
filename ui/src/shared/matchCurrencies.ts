import { currencyName } from "./format";

/** The codes whose code or name contains the text, in any case, sorted by code. */
export function matchCurrencies(codes: readonly string[], text: string): string[] {
  const wanted = text.trim().toLowerCase();
  return codes
    .filter((code) => `${code} ${currencyName(code)}`.toLowerCase().includes(wanted))
    .sort();
}
