import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import type { QuoteToCheck } from "../api/client";
import { quoteLimitsQuery } from "../api/queries";
import type { QuoteCheckResult } from "../api/schemas";
import { formatBps, formatRate } from "../shared/format";
import { StatusBadge } from "../shared/StatusBadge";
import { ageLimits, limitUse } from "./limitUse";

const SUMMARY = {
  PASS: "No problems found.",
  WARN: "Nothing failed, but look at this first.",
  FAIL: "Do not rely on this quote.",
};

interface CheckResultProps {
  quote: QuoteToCheck;
  result: QuoteCheckResult;
  /** The form no longer has the quote that was checked. */
  outdated: boolean;
}

/** Takes the focus when it appears, so a screen reader reads it, and scrolls into view on a phone. */
export function CheckResult({ quote, result, outdated }: CheckResultProps) {
  const heading = useRef<HTMLHeadingElement>(null);
  const limits = useQuery(quoteLimitsQuery(quote.pair));
  const found = new Set(result.findings.map(({ code }) => code));
  const card = useRef<HTMLElement>(null);
  useEffect(() => {
    // The browser would scroll only as far as the heading, and hide the reasons below it.
    heading.current?.focus({ preventScroll: true });
    card.current?.scrollIntoView({ block: "nearest" });
  }, []);

  return (
    <section
      className={`card result result-${result.status.toLowerCase()}`}
      aria-labelledby="result-heading"
      ref={card}
    >
      <h2 id="result-heading" ref={heading} tabIndex={-1}>
        Result: <StatusBadge status={result.status} />
      </h2>
      <div role="status">
        {outdated && (
          <p className="notice notice-warn">
            The form has changed since this check. Check the quote again.
          </p>
        )}
      </div>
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
        <Figure
          name="Spread"
          value={result.spreadBps}
          format={basisPoints}
          limit={limits.data?.maxSpreadBps}
          over={found.has("SPREAD_TOO_WIDE")}
        />
        <Figure
          name="Deviation"
          value={result.deviationBps}
          format={basisPoints}
          limit={limits.data?.maxDeviationBps}
          over={found.has("DEVIATION_TOO_LARGE")}
        />
      </dl>
      {limits.data && <p className="hint">{ageLimits(limits.data)}</p>}
      {limits.isError && <p className="hint">The limits could not be loaded.</p>}
    </section>
  );
}

interface FigureProps {
  name: string;
  value: number | null;
  format: (value: number) => string;
  /** Without one, the figure is shown alone. */
  limit?: number | undefined;
  over?: boolean;
}

function Figure({ name, value, format, limit, over = false }: FigureProps) {
  return (
    <div>
      <dt>{name}</dt>
      <dd>
        {value === null ? "Not calculated" : format(value)}
        {value !== null && limit !== undefined && (
          <LimitUse {...limitUse(value, limit, over)} over={over} />
        )}
      </dd>
    </div>
  );
}

interface LimitUseProps {
  percent: number;
  text: string;
  over: boolean;
}

function LimitUse({ percent, text, over }: LimitUseProps) {
  return (
    <>
      <span className="hint limit-use">{text}</span>
      <span className={over ? "limit-bar over" : "limit-bar"} aria-hidden="true">
        <span style={{ width: `${percent}%` }} />
      </span>
    </>
  );
}

function basisPoints(value: number): string {
  return `${formatBps(value)} basis points`;
}
