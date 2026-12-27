import { type FormEvent, useRef, useState } from "react";
import { flushSync } from "react-dom";
import type { QuoteToCheck } from "../api/client";
import type { FieldError } from "../api/schemas";
import { CurrencySelect } from "../shared/CurrencySelect";
import { Field } from "../shared/Field";
import { localDateTime } from "./localDateTime";
import type { Pair } from "./pair";
import { type QuoteErrors, type QuoteField, validateQuote } from "./validateQuote";

interface QuoteFormProps {
  currencies: readonly string[];
  pair: Pair;
  onPairChange: (pair: Pair) => void;
  checking: boolean;
  /** Calls `onRefused` with the fields the service did not accept. */
  onCheck: (quote: QuoteToCheck, onRefused: (errors: readonly FieldError[]) => void) => void;
  id: string;
}

const TIME_ZONE = Intl.DateTimeFormat().resolvedOptions().timeZone;

export function QuoteForm({
  currencies,
  pair,
  onPairChange,
  checking,
  onCheck,
  id,
}: QuoteFormProps) {
  const form = useRef<HTMLFormElement>(null);
  const [bid, setBid] = useState("");
  const [ask, setAsk] = useState("");
  const [useCurrentTime, setUseCurrentTime] = useState(true);
  const [time, setTime] = useState("");
  const [errors, setErrors] = useState<QuoteErrors>({});

  function clearError(field: QuoteField) {
    setErrors(({ [field]: _cleared, ...others }) => others);
  }

  function changePair(changed: Pair) {
    clearError("pair");
    onPairChange(changed);
  }

  /** Shows the errors at once, so that the first marked field exists to take the focus. */
  function showErrors(found: QuoteErrors) {
    flushSync(() => setErrors(found));
    form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus();
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (checking) {
      return;
    }
    const checked = validateQuote({ ...pair, bid, ask, useCurrentTime, time }, new Date());
    if ("errors" in checked) {
      showErrors(checked.errors);
      return;
    }
    setErrors({});
    onCheck(checked.quote, (refused) =>
      showErrors(Object.fromEntries(refused.map(({ field, message }) => [field, message]))),
    );
  }

  return (
    <form className="card" id={id} ref={form} onSubmit={submit} noValidate>
      <h2>Quote</h2>
      <div className="pair">
        <Field label="Base currency">
          {(control) => (
            <CurrencySelect
              control={control}
              currencies={currencies}
              value={pair.base}
              onChange={(base) => changePair({ ...pair, base })}
            />
          )}
        </Field>
        <button
          type="button"
          className="swap"
          aria-label="Swap currencies"
          onClick={() => changePair({ base: pair.quote, quote: pair.base })}
        >
          ⇄
        </button>
        <Field label="Quote currency" error={errors.pair}>
          {(control) => (
            <CurrencySelect
              control={control}
              currencies={currencies}
              value={pair.quote}
              onChange={(quote) => changePair({ ...pair, quote })}
            />
          )}
        </Field>
      </div>
      <fieldset>
        <legend>
          Prices in {pair.quote} for 1 {pair.base}
        </legend>
        <div className="prices">
          <Field label="Bid" error={errors.bid}>
            {(control) => (
              <input
                {...control}
                inputMode="decimal"
                autoComplete="off"
                value={bid}
                onChange={(event) => {
                  clearError("bid");
                  setBid(event.target.value);
                }}
              />
            )}
          </Field>
          <Field label="Ask" error={errors.ask}>
            {(control) => (
              <input
                {...control}
                inputMode="decimal"
                autoComplete="off"
                value={ask}
                onChange={(event) => {
                  clearError("ask");
                  setAsk(event.target.value);
                }}
              />
            )}
          </Field>
        </div>
      </fieldset>
      <fieldset>
        <legend>Time of the quote</legend>
        <label className="choice">
          <input
            type="radio"
            name="time"
            checked={useCurrentTime}
            onChange={() => {
              clearError("timestamp");
              setUseCurrentTime(true);
            }}
          />
          When I press Check quote
        </label>
        <label className="choice">
          <input
            type="radio"
            name="time"
            checked={!useCurrentTime}
            onChange={() => {
              setTime(localDateTime(new Date()));
              setUseCurrentTime(false);
            }}
          />
          Set the time myself
        </label>
        {!useCurrentTime && (
          <Field label={`Date and time (${TIME_ZONE})`} error={errors.timestamp}>
            {(control) => (
              <input
                {...control}
                type="datetime-local"
                step="1"
                value={time}
                onChange={(event) => {
                  clearError("timestamp");
                  setTime(event.target.value);
                }}
              />
            )}
          </Field>
        )}
      </fieldset>
      <button type="submit" className="primary" aria-disabled={checking}>
        {checking ? "Checking…" : "Check quote"}
      </button>
    </form>
  );
}
