import { type FormEvent, type ReactNode, useRef, useState } from "react";
import { flushSync } from "react-dom";
import type { QuoteToCheck } from "../api/client";
import type { FieldError } from "../api/schemas";
import { CurrencySelect } from "../shared/CurrencySelect";
import { Field } from "../shared/Field";
import type { Pair } from "./pair";
import { enteredTime, NOW, QuoteTimeFields } from "./QuoteTimeFields";
import { type QuoteErrors, type QuoteField, validateQuote } from "./validateQuote";

interface QuoteFormProps {
  currencies: readonly string[];
  pair: Pair;
  onPairChange: (pair: Pair) => void;
  checking: boolean;
  /** Calls `onRefused` with the fields the service did not accept. */
  onCheck: (quote: QuoteToCheck, onRefused: (errors: readonly FieldError[]) => void) => void;
  /** The user changed something in the form. A new pair is told through `onPairChange`. */
  onEdit: () => void;
  id: string;
  /** Shown between the currencies and the prices. */
  children?: ReactNode;
}

export function QuoteForm({
  currencies,
  pair,
  onPairChange,
  checking,
  onCheck,
  onEdit,
  id,
  children,
}: QuoteFormProps) {
  const form = useRef<HTMLFormElement>(null);
  const [bid, setBid] = useState("");
  const [ask, setAsk] = useState("");
  const [quoteTime, setQuoteTime] = useState(NOW);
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
    const checked = validateQuote(
      { ...pair, bid, ask, useCurrentTime: quoteTime.useCurrentTime, time: enteredTime(quoteTime) },
      new Date(),
    );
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
    <form className="card" id={id} ref={form} onSubmit={submit} onChange={onEdit} noValidate>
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
          <span aria-hidden="true">⇄</span>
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
      {children}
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
      <QuoteTimeFields
        value={quoteTime}
        onChange={(changed) => {
          clearError("timestamp");
          setQuoteTime(changed);
        }}
        error={errors.timestamp}
      />
      <button type="submit" className="primary" aria-disabled={checking}>
        {checking ? "Checking…" : "Check quote"}
      </button>
    </form>
  );
}
