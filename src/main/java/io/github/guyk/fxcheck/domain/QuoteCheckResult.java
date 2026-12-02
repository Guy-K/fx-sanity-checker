package io.github.guyk.fxcheck.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Outcome of a quote check. Mid, the reference rate, spread and deviation are null when bid or ask
 * is not positive. Deviation is also null when the reference rate rounds to zero, because dividing
 * by it is undefined.
 */
public record QuoteCheckResult(
    Status status,
    List<Finding> findings,
    BigDecimal mid,
    BigDecimal referenceRate,
    BigDecimal spreadBps,
    BigDecimal deviationBps) {

  public QuoteCheckResult {
    Objects.requireNonNull(status, "status");
    findings = List.copyOf(Objects.requireNonNull(findings, "findings"));
  }
}
