package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.CurrencyPair;
import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;

/** The limits that a quote for {@code pair} is checked against. A figure on its limit passes. */
public record QuoteLimitsResponse(
    String pair,
    int maxSpreadBps,
    int maxDeviationBps,
    long maxQuoteAgeSeconds,
    int maxReferenceAgeDays) {

  static QuoteLimitsResponse of(CurrencyPair pair, QuoteCheckPolicy policy) {
    return new QuoteLimitsResponse(
        pair.base().getCurrencyCode() + pair.quote().getCurrencyCode(),
        policy.maxSpreadBps(),
        policy.maxDeviationBps(),
        policy.maxQuoteAge().toSeconds(),
        policy.maxReferenceAgeDays());
  }
}
