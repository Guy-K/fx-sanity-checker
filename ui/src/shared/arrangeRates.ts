import { currencyName } from "./format";

export type SortColumn = "currency" | "rate";

/** How the user wants to see a table of rates. */
export interface Arrangement {
  search: string;
  sort: SortColumn;
  descending: boolean;
}

export const DEFAULT_ARRANGEMENT: Arrangement = { search: "", sort: "currency", descending: false };

/** The rates whose code or name contains the search text, in any case, in the chosen order. */
export function arrangeRates(
  rates: Record<string, number>,
  { search, sort, descending }: Arrangement,
): [code: string, rate: number][] {
  const wanted = search.trim().toLowerCase();
  const found = Object.entries(rates)
    .filter(([code]) => `${code} ${currencyName(code)}`.toLowerCase().includes(wanted))
    .sort(([a, rateA], [b, rateB]) => (sort === "rate" ? rateA - rateB : a < b ? -1 : 1));
  return descending ? found.reverse() : found;
}

/** The order after pressing a column heading. A second press turns it around. */
export function sortedBy(current: Arrangement, column: SortColumn): Arrangement {
  return {
    ...current,
    sort: column,
    descending: current.sort === column && !current.descending,
  };
}
