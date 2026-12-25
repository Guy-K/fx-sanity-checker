package io.github.guyk.fxcheck.config;

import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import java.time.Duration;

/**
 * Limits for one pair from {@code fxcheck.policy.pairs.*}. A limit left out is null and keeps the
 * default.
 */
public record PairPolicyProperties(
    Integer maxSpreadBps,
    Integer maxDeviationBps,
    Duration maxQuoteAge,
    Integer maxReferenceAgeDays) {

  QuoteCheckPolicy toPolicy(QuoteCheckPolicyProperties defaults) {
    return new QuoteCheckPolicyProperties(
            maxSpreadBps == null ? defaults.maxSpreadBps() : maxSpreadBps,
            maxDeviationBps == null ? defaults.maxDeviationBps() : maxDeviationBps,
            maxQuoteAge == null ? defaults.maxQuoteAge() : maxQuoteAge,
            maxReferenceAgeDays == null ? defaults.maxReferenceAgeDays() : maxReferenceAgeDays,
            defaults.pairs())
        .toPolicy();
  }
}
