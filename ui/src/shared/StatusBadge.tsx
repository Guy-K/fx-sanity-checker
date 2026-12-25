import type { QuoteCheckResult } from "../api/schemas";

const ICON = { PASS: "✓", WARN: "!", FAIL: "✕" };

/** The status in a word and a symbol, so it does not depend on seeing the colour. */
export function StatusBadge({ status }: { status: QuoteCheckResult["status"] }) {
  return (
    <strong className={`badge badge-${status.toLowerCase()}`}>
      <span aria-hidden="true" data-icon={ICON[status]} />
      {status}
    </strong>
  );
}
