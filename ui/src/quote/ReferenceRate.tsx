import { useQuery } from "@tanstack/react-query";
import { crossRateQuery } from "../api/queries";
import type { CrossRate } from "../api/schemas";
import { ErrorNotice } from "../shared/ErrorNotice";
import { formatDate, formatRate } from "../shared/format";
import { Loading } from "../shared/Loading";
import type { Pair } from "./pair";

/** The service gives this rate with 6 decimal places, which is few for a rate below this. */
const COARSE_BELOW = 0.01;

interface ReferenceRateProps {
  pair: Pair;
  /** Part of the form, instead of a card of its own. */
  inForm?: boolean;
}

export function ReferenceRate({ pair, inForm = false }: ReferenceRateProps) {
  const Heading = inForm ? "h3" : "h2";
  return (
    <section className={inForm ? "reference-in-form" : "card"} aria-labelledby="reference-heading">
      <Heading id="reference-heading">Reference rate</Heading>
      {pair.base === pair.quote ? (
        <p>Choose two different currencies to see their rate.</p>
      ) : (
        <PairRate pair={pair} />
      )}
    </section>
  );
}

function PairRate({ pair }: { pair: Pair }) {
  const { data, error, refetch } = useQuery(crossRateQuery(pair.base, pair.quote));
  if (data) {
    return <Rate cross={data} />;
  }
  if (error) {
    return <ErrorNotice error={error} onRetry={() => void refetch()} />;
  }
  return <Loading label="Loading the rate…" lines={1} />;
}

function Rate({ cross }: { cross: CrossRate }) {
  return (
    <>
      <p className="reference-rate">
        1 {cross.from} = {formatRate(cross.rate)} {cross.to}
      </p>
      <p className="hint">European Central Bank, {formatDate(cross.date)}</p>
      {cross.rate < COARSE_BELOW && (
        <p className="hint">Rounded to 6 decimal places. The check uses more.</p>
      )}
    </>
  );
}
