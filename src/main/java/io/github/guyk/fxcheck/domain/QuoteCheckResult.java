package io.github.guyk.fxcheck.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Outcome of a quote check. Mid, the reference rate, spread and deviation are null when bid or ask
 * is not positive, because those ratios are not meaningful then.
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
