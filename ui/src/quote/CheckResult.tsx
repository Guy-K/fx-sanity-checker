import { useEffect, useRef } from "react";
import type { QuoteToCheck } from "../api/client";
import type { QuoteCheckResult } from "../api/schemas";
import { formatBps, formatRate } from "../shared/format";
import { StatusBadge } from "../shared/StatusBadge";

const SUMMARY = {
  PASS: "No problems found.",
  WARN: "Nothing failed, but look at this first.",
  FAIL: "Do not rely on this quote.",
};

interface CheckResultProps {
  quote: QuoteToCheck;
  result: QuoteCheckResult;
}

/** Takes the focus when it appears, so a phone scrolls to it and a screen reader reads it. */
export function CheckResult({ quote, result }: CheckResultProps) {
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => heading.current?.focus(), []);

  return (
    <section className="card" aria-labelledby="result-heading">
      <h2 id="result-heading" ref={heading} tabIndex={-1}>
        Result: <StatusBadge status={result.status} />
      </h2>
      <p className="hint">
        {quote.pair.slice(0, 3)}/{quote.pair.slice(3)}, bid {formatRate(quote.bid)}, ask{" "}
        {formatRate(quote.ask)}
      </p>
      <p>{SUMMARY[result.status]}</p>
      {result.findings.length > 0 && (
        <ul className="findings" aria-label="Findings">
          {result.findings.map((finding) => (
            <li key={finding.code}>
              <StatusBadge status={finding.severity} />
              <span>{finding.message}</span>
            </li>
          ))}
        </ul>
      )}
      <dl className="figures">
        <Figure name="Mid" value={result.mid} format={formatRate} />
        <Figure name="Reference rate" value={result.referenceRate} format={formatRate} />
        <Figure name="Spread" value={result.spreadBps} format={basisPoints} />
        <Figure name="Deviation" value={result.deviationBps} format={basisPoints} />
      </dl>
    </section>
  );
}

interface FigureProps {
  name: string;
  value: number | null;
  format: (value: number) => string;
}

function Figure({ name, value, format }: FigureProps) {
  return (
    <div>
      <dt>{name}</dt>
      <dd>{value === null ? "Not calculated" : format(value)}</dd>
    </div>
  );
}

function basisPoints(value: number): string {
  return `${formatBps(value)} basis points`;
}
