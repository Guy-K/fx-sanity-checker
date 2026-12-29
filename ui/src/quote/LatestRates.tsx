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
import { useIsPhone } from "../shared/useIsPhone";
import type { Pair } from "./pair";

interface LatestRatesProps {
  currencies: readonly string[];
  onUse: (pair: Pair) => void;
}

export function LatestRates({ currencies, onUse }: LatestRatesProps) {
  const isPhone = useIsPhone();
  // Folded on a phone, where the table is several screens long, until the user chooses.
  const [chosen, setChosen] = useState<boolean>();
  const open = chosen ?? !isPhone;
  const [base, setBase] = useState("EUR");
  const [arrangement, setArrangement] = useState(DEFAULT_ARRANGEMENT);
  return (
    <section aria-labelledby="latest-heading">
      <details
        className="card"
        open={open}
        onToggle={(event) => {
          // It also fires after a change of screen width, which is not a choice.
          if (event.currentTarget.open !== open) {
            setChosen(event.currentTarget.open);
          }
        }}
      >
        <summary>
          <h2 id="latest-heading">Latest rates</h2>
        </summary>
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
      </details>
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
