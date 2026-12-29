import { useMutation, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { ApiError, checkQuote } from "../api/client";
import { latestRatesQuery } from "../api/queries";
import { ErrorNotice } from "../shared/ErrorNotice";
import { Loading } from "../shared/Loading";
import { useIsPhone } from "../shared/useIsPhone";
import { CheckResult } from "./CheckResult";
import { LatestRates } from "./LatestRates";
import type { Pair } from "./pair";
import { QuoteForm } from "./QuoteForm";
import { ReferenceRate } from "./ReferenceRate";

/** The service checks every pair against the euro rates, so these are the currencies it knows. */
const CHECK_BASE = "EUR";

const FORM_ID = "quote-form";

export function QuoteCheckPage() {
  return (
    <>
      <title>FX Rate Sanity Checker</title>
      <QuoteCheckLoader />
    </>
  );
}

function QuoteCheckLoader() {
  const { data, error, refetch } = useQuery(latestRatesQuery(CHECK_BASE));
  if (data) {
    return <QuoteCheck currencies={[CHECK_BASE, ...Object.keys(data.rates)].sort()} />;
  }
  if (error) {
    return <ErrorNotice error={error} onRetry={() => void refetch()} />;
  }
  return <Loading label="Loading currencies…" lines={10} />;
}

function QuoteCheck({ currencies }: { currencies: readonly string[] }) {
  const [pair, setPair] = useState<Pair>({ base: "EUR", quote: "USD" });
  const [edited, setEdited] = useState(false);
  const isPhone = useIsPhone();
  const check = useMutation({ mutationFn: checkQuote });

  return (
    <div className="quote-check">
      <QuoteForm
        id={FORM_ID}
        currencies={currencies}
        pair={pair}
        onPairChange={setPair}
        checking={check.isPending}
        onEdit={() => setEdited(true)}
        onCheck={(quote, onRefused) => {
          setEdited(false);
          check.mutate(quote, {
            onError: (error) => {
              if (error instanceof ApiError) {
                onRefused(error.fieldErrors);
              }
            },
          });
        }}
      >
        {isPhone && <ReferenceRate pair={pair} inForm />}
      </QuoteForm>
      <div className="answers">
        {check.isError && <ErrorNotice error={check.error} onRetry={resubmit} />}
        {check.isSuccess && (
          <CheckResult
            key={check.submittedAt}
            quote={check.variables}
            result={check.data}
            outdated={edited || check.variables.pair !== pair.base + pair.quote}
          />
        )}
        {!isPhone && <ReferenceRate pair={pair} />}
      </div>
      <LatestRates
        currencies={currencies}
        onUse={(used) => {
          setPair(used);
          form()?.querySelector("input")?.focus();
        }}
      />
    </div>
  );
}

/** Sends the form as it is now, so the retry gets a new current time. */
function resubmit() {
  form()?.requestSubmit();
}

function form(): HTMLFormElement | null {
  return document.querySelector<HTMLFormElement>(`form#${FORM_ID}`);
}
