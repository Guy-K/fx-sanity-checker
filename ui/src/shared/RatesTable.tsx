import { type ReactNode, useState } from "react";
import { Field } from "./Field";
import { currencyName, formatRate } from "./format";
import { matchCurrencies } from "./matchCurrencies";

interface RatesTableProps {
  base: string;
  rates: Record<string, number>;
  /** Names the table for a screen reader. */
  caption: string;
  /** What can be done with one currency. */
  action?: (code: string) => ReactNode;
}

/** One row per currency, with a search. Narrow enough for a phone. */
export function RatesTable({ base, rates, caption, action }: RatesTableProps) {
  const [search, setSearch] = useState("");
  const codes = matchCurrencies(Object.keys(rates), search);
  return (
    <>
      <Field label="Find a currency">
        {(control) => (
          <input
            {...control}
            type="search"
            autoComplete="off"
            placeholder="Code or name"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        )}
      </Field>
      {codes.length === 0 ? (
        <p>No currency matches “{search}”.</p>
      ) : (
        <table className="rates">
          <caption className="visually-hidden">{caption}</caption>
          <thead>
            <tr>
              <th scope="col">Currency</th>
              <th scope="col">Rate for 1 {base}</th>
              {action && (
                <th scope="col">
                  <span className="visually-hidden">Action</span>
                </th>
              )}
            </tr>
          </thead>
          <tbody>
            {codes.map((code) => (
              <tr key={code}>
                <th scope="row">
                  <span className="code">{code}</span>
                  <span className="hint">{currencyName(code)}</span>
                </th>
                <td>{formatRate(rates[code] ?? Number.NaN)}</td>
                {action && <td>{action(code)}</td>}
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}
