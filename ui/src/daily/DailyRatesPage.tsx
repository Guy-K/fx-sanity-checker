import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useSearchParams } from "react-router";
import { ApiError } from "../api/client";
import { dailyRatesQuery } from "../api/queries";
import type { DailyRates } from "../api/schemas";
import { type Arrangement, DEFAULT_ARRANGEMENT } from "../shared/arrangeRates";
import { CurrencySelect } from "../shared/CurrencySelect";
import { ErrorNotice } from "../shared/ErrorNotice";
import { Field } from "../shared/Field";
import { formatDate } from "../shared/format";
import { Loading } from "../shared/Loading";
import { RatesTable } from "../shared/RatesTable";
import {
  addDays,
  dayProblem,
  FIRST_DAY,
  nextDayWithRates,
  previousDayWithRates,
  todayUtc,
} from "./day";
import { downloadText } from "./downloadText";
import { ratesCsv } from "./ratesCsv";

const DEFAULT_BASE = "EUR";
const CURRENCY_CODE = /^[A-Z]{3}$/;

/** The day and the base are in the address, so a page can be bookmarked or shared. */
export function DailyRatesPage() {
  const [params, setParams] = useSearchParams();
  const [arrangement, setArrangement] = useState(DEFAULT_ARRANGEMENT);
  const today = todayUtc(new Date());
  const day = params.get("date") ?? today;
  const baseInAddress = (params.get("base") ?? "").toUpperCase();
  const base = CURRENCY_CODE.test(baseInAddress) ? baseInAddress : DEFAULT_BASE;
  const problem = dayProblem(day, today);
  const steps = useDaySteps(day, today, problem === undefined);

  /** Replaces the address, so that Back leaves the page and does not go through every day. */
  function show(changed: { date?: string; base?: string }) {
    steps.cancel();
    setParams({ date: day, base, ...changed }, { replace: true });
  }

  return (
    <section className="card daily" aria-labelledby="daily-heading">
      <title>Rates by day – FX Rate Sanity Checker</title>
      <h2 id="daily-heading">Rates by day</h2>
      <div className="day">
        <Field label="Day" error={problem}>
          {(control) => (
            <input
              {...control}
              type="date"
              min={FIRST_DAY}
              max={today}
              value={day}
              onChange={(event) => show({ date: event.target.value })}
            />
          )}
        </Field>
        <div className="steps">
          <StepButton
            label="Previous day"
            blocked={!steps.hasPrevious}
            onStep={() => steps.previous((date) => show({ date }))}
          />
          <StepButton
            label="Next day"
            blocked={!steps.hasNext}
            onStep={() => steps.next((date) => show({ date }))}
          />
        </div>
      </div>
      {problem === undefined && (
        <DayRates
          day={day}
          base={base}
          onBaseChange={(changed) => show({ base: changed })}
          arrangement={arrangement}
          onArrange={setArrangement}
        />
      )}
    </section>
  );
}

type Step = -1 | 1;

/** Steps to the nearest day with its own rates, so past weekends and holidays. */
function useDaySteps(day: string, today: string, enabled: boolean) {
  const client = useQueryClient();
  const shown = useQuery({ ...dailyRatesQuery(day, DEFAULT_BASE), enabled });
  const latest = useQuery({ ...dailyRatesQuery(today, DEFAULT_BASE), enabled });
  const published = shown.data?.date ?? day;
  const newest = latest.data?.date ?? today;

  const { mutate, reset, isPending } = useMutation({
    mutationFn: (step: Step) => {
      const publishedOn = async (asked: string) =>
        (await client.fetchQuery(dailyRatesQuery(asked, DEFAULT_BASE))).date;
      return step === -1
        ? previousDayWithRates(published, publishedOn)
        : nextDayWithRates(published, newest, publishedOn);
    },
  });

  /** After a failure it shows the neighbouring day, where the user sees why and can try again. */
  function go(step: Step, onDay: (day: string) => void) {
    mutate(step, { onSuccess: onDay, onError: () => onDay(addDays(published, step)) });
  }

  return {
    hasPrevious: enabled && !isPending && published > FIRST_DAY,
    // Until the newest day is known, the step could end on a weekend.
    hasNext: enabled && !isPending && !latest.isPending && published < newest,
    previous: (onDay: (day: string) => void) => go(-1, onDay),
    next: (onDay: (day: string) => void) => go(1, onDay),
    /** Forgets a step that is under way, for when the user has chosen something else. */
    cancel: reset,
  };
}

interface StepButtonProps {
  label: string;
  blocked: boolean;
  onStep: () => void;
}

/** Stays in place when it is blocked, so that a keyboard user does not lose the focus. */
function StepButton({ label, blocked, onStep }: StepButtonProps) {
  return (
    <button type="button" aria-disabled={blocked} onClick={() => !blocked && onStep()}>
      {label}
    </button>
  );
}

interface DayRatesProps {
  day: string;
  base: string;
  onBaseChange: (base: string) => void;
  arrangement: Arrangement;
  onArrange: (arrangement: Arrangement) => void;
}

function DayRates({ day, base, onBaseChange, arrangement, onArrange }: DayRatesProps) {
  // The euro rates name every currency of the day, also when the chosen base has no rate.
  const euro = useQuery(dailyRatesQuery(day, DEFAULT_BASE));
  const { data, error, refetch } = useQuery(dailyRatesQuery(day, base));
  const currencies = new Set([DEFAULT_BASE, base, ...Object.keys(euro.data?.rates ?? {})]);
  const unknownBase =
    error instanceof ApiError && error.fieldErrors.some(({ field }) => field === "base");
  return (
    <>
      <Field
        label="Rates for 1 unit of"
        error={unknownBase ? `${base} is not a currency. Choose one from the list` : undefined}
      >
        {(control) => (
          <CurrencySelect
            control={control}
            currencies={[...currencies].sort()}
            value={base}
            onChange={onBaseChange}
          />
        )}
      </Field>
      {data && <Rates daily={data} arrangement={arrangement} onArrange={onArrange} />}
      {!data && error && !unknownBase && (
        <ErrorNotice error={error} onRetry={() => void refetch()} />
      )}
      {!data && !error && <Loading label="Loading the rates…" lines={12} />}
    </>
  );
}

interface RatesProps {
  daily: DailyRates;
  arrangement: Arrangement;
  onArrange: (arrangement: Arrangement) => void;
}

function Rates({ daily, arrangement, onArrange }: RatesProps) {
  function download() {
    const { name, text } = ratesCsv(daily);
    downloadText(name, text);
  }

  return (
    <>
      {daily.date !== daily.requestedDate && (
        <p className="notice notice-warn" role="status">
          There are no rates for {formatDate(daily.requestedDate)}. These are the last ones before
          it, from {formatDate(daily.date)}.
        </p>
      )}
      <p className="hint">
        European Central Bank, {formatDate(daily.date)}. Published on working days at about 16:00 in
        Frankfurt.
      </p>
      <button type="button" className="download" onClick={download}>
        Download CSV
      </button>
      <RatesTable
        base={daily.base}
        rates={daily.rates}
        caption={`Rates for 1 ${daily.base} on ${formatDate(daily.date)}`}
        arrangement={arrangement}
        onArrange={onArrange}
      />
    </>
  );
}
