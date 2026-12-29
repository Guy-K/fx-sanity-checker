import type { ReactNode } from "react";
import { type Arrangement, arrangeRates, type SortColumn, sortedBy } from "./arrangeRates";
import { Field } from "./Field";
import { currencyName, formatRate } from "./format";

interface RatesTableProps {
  base: string;
  rates: Record<string, number>;
  /** Names the table for a screen reader. */
  caption: string;
  /** Kept by the page, so that it stays while other rates are loaded. */
  arrangement: Arrangement;
  onArrange: (arrangement: Arrangement) => void;
  /** What can be done with one currency. */
  action?: (code: string) => ReactNode;
}

/** One row per currency, with a search and an order. Narrow enough for a phone. */
export function RatesTable({
  base,
  rates,
  caption,
  arrangement,
  onArrange,
  action,
}: RatesTableProps) {
  const rows = arrangeRates(rates, arrangement);
  const total = Object.keys(rates).length;
  const sort = { arrangement, onArrange };
  return (
    <>
      <Field label="Find a currency">
        {(control) => (
          <input
            {...control}
            type="search"
            autoComplete="off"
            placeholder="Code or name"
            value={arrangement.search}
            onChange={(event) => onArrange({ ...arrangement, search: event.target.value })}
          />
        )}
      </Field>
      {/* Tells a screen reader what a search did. */}
      <p className="hint" aria-live="polite">
        {rows.length === total ? total : `${rows.length} of ${total}`} currencies
      </p>
      {rows.length === 0 ? (
        <p>No currency matches “{arrangement.search}”.</p>
      ) : (
        <table className="rates">
          <caption className="visually-hidden">{caption}</caption>
          <thead>
            <tr>
              <SortableHeading {...sort} column="currency" label="Currency" />
              <SortableHeading {...sort} column="rate" label={`Rate for 1 ${base}`} />
              {action && (
                <th scope="col">
                  <span className="visually-hidden">Action</span>
                </th>
              )}
            </tr>
          </thead>
          <tbody>
            {rows.map(([code, rate]) => (
              <tr key={code}>
                <th scope="row">
                  <span className="code">{code}</span>
                  <span className="hint">{currencyName(code)}</span>
                </th>
                <td>{formatRate(rate)}</td>
                {action && <td>{action(code)}</td>}
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}

interface SortableHeadingProps {
  column: SortColumn;
  label: string;
  arrangement: Arrangement;
  onArrange: (arrangement: Arrangement) => void;
}

function SortableHeading({ column, label, arrangement, onArrange }: SortableHeadingProps) {
  const sorted = arrangement.sort === column;
  const order = arrangement.descending ? "descending" : "ascending";
  return (
    <th scope="col" {...(sorted ? { "aria-sort": order } : {})}>
      <button type="button" onClick={() => onArrange(sortedBy(arrangement, column))}>
        {label}
        <span aria-hidden="true">{sorted ? (arrangement.descending ? " ↓" : " ↑") : " ↕"}</span>
      </button>
    </th>
  );
}
