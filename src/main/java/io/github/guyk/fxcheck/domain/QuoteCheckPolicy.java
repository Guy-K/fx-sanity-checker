package io.github.guyk.fxcheck.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * Limits for a quote check. Defaults are 20 bps of spread, 100 bps of deviation, 5 minutes of quote
 * age and 4 days of reference age.
 */
public record QuoteCheckPolicy(
    int maxSpreadBps, int maxDeviationBps, Duration maxQuoteAge, int maxReferenceAgeDays) {

  public QuoteCheckPolicy {
    Objects.requireNonNull(maxQuoteAge, "maxQuoteAge");
  }

  public static QuoteCheckPolicy defaults() {
    return new QuoteCheckPolicy(20, 100, Duration.ofMinutes(5), 4);
  }
}
