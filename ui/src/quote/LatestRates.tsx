import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { latestRatesQuery } from "../api/queries";
import { type Arrangement, DEFAULT_ARRANGEMENT } from "../shared/arrangeRates";
import { CurrencySelect } from "../shared/CurrencySelect";
import { ErrorNotice } from "../shared/ErrorNotice";
import { Field } from "../shared/Field";
import { formatDate } from "../shared/format";
import { Loading } from "../shared/Loading";
import { RatesTable } from "../shared/RatesTable";
import type { Pair } from "./pair";

interface LatestRatesProps {
  currencies: readonly string[];
  onUse: (pair: Pair) => void;
}

export function LatestRates({ currencies, onUse }: LatestRatesProps) {
  const [base, setBase] = useState("EUR");
  const [arrangement, setArrangement] = useState(DEFAULT_ARRANGEMENT);
  return (
    <section className="card" aria-labelledby="latest-heading">
      <h2 id="latest-heading">Latest rates</h2>
      <Field label="Rates for 1 unit of">
        {(control) => (
          <CurrencySelect
            control={control}
            currencies={currencies}
            value={base}
            onChange={setBase}
          />
        )}
      </Field>
      <Rates base={base} onUse={onUse} arrangement={arrangement} onArrange={setArrangement} />
    </section>
  );
}

interface RatesProps {
  base: string;
  onUse: (pair: Pair) => void;
  arrangement: Arrangement;
  onArrange: (arrangement: Arrangement) => void;
}

function Rates({ base, onUse, arrangement, onArrange }: RatesProps) {
  const { data, error, refetch } = useQuery(latestRatesQuery(base));
  if (data) {
    return (
      <>
        <p className="hint">European Central Bank, {formatDate(data.date)}</p>
        <RatesTable
          base={data.base}
          rates={data.rates}
          caption={`Latest rates for 1 ${data.base}`}
          arrangement={arrangement}
          onArrange={onArrange}
          action={(quote) => (
            <button
              type="button"
              aria-label={`Use ${data.base}/${quote}`}
              onClick={() => onUse({ base: data.base, quote })}
            >
              Use
            </button>
          )}
        />
      </>
    );
  }
  if (error) {
    return <ErrorNotice error={error} onRetry={() => void refetch()} />;
  }
  return <Loading label="Loading the rates…" lines={12} />;
}
