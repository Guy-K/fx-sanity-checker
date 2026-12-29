import { useEffect, useState } from "react";
import { Field } from "../shared/Field";
import { localDateTime } from "./localDateTime";
import { quoteAge } from "./quoteAge";

const TIME_ZONE = Intl.DateTimeFormat().resolvedOptions().timeZone;

const AGE_UPDATE_MS = 10_000;

/** When the quote was made: the moment of the check, or a day and time the user enters. */
export interface QuoteTime {
  useCurrentTime: boolean;
  day: string;
  time: string;
}

export const NOW: QuoteTime = { useCurrentTime: true, day: "", time: "" };

/** Empty until both parts are there. */
export function enteredTime({ day, time }: QuoteTime): string {
  return day === "" || time === "" ? "" : `${day}T${time}`;
}

interface QuoteTimeFieldsProps {
  value: QuoteTime;
  onChange: (value: QuoteTime) => void;
  error: string | undefined;
}

export function QuoteTimeFields({ value, onChange, error }: QuoteTimeFieldsProps) {
  return (
    <fieldset>
      <legend>Time of the quote</legend>
      <div className="switch">
        <label>
          <input
            type="radio"
            name="time"
            checked={value.useCurrentTime}
            onChange={() => onChange(NOW)}
          />
          Now
        </label>
        <label>
          <input
            type="radio"
            name="time"
            checked={!value.useCurrentTime}
            onChange={() => onChange({ useCurrentTime: false, ...localDateTime(new Date()) })}
          />
          Set time
        </label>
      </div>
      {!value.useCurrentTime && <EnteredTime value={value} onChange={onChange} error={error} />}
    </fieldset>
  );
}

function EnteredTime({ value, onChange, error }: QuoteTimeFieldsProps) {
  const now = useNow();
  const age = quoteAge(new Date(enteredTime(value)), now);
  const dayIsMissing = value.day === "";
  return (
    <>
      <div className="entered-time">
        <Field label="Date" error={dayIsMissing ? error : undefined}>
          {(control) => (
            <input
              {...control}
              type="date"
              max={localDateTime(now).day}
              value={value.day}
              onChange={(event) => onChange({ ...value, day: event.target.value })}
            />
          )}
        </Field>
        <Field label="Time" error={dayIsMissing ? undefined : error}>
          {(control) => (
            <input
              {...control}
              type="time"
              value={value.time}
              onChange={(event) => onChange({ ...value, time: event.target.value })}
            />
          )}
        </Field>
      </div>
      <p className="hint quote-age">
        {age !== undefined && `${age}, `}
        {TIME_ZONE} time
      </p>
    </>
  );
}

/** The current time, kept up to date while it is shown. */
function useNow(): Date {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), AGE_UPDATE_MS);
    return () => clearInterval(timer);
  }, []);
  return now;
}
