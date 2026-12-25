package io.github.guyk.fxcheck.config;

import io.github.guyk.fxcheck.domain.CurrencyPair;
import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Quote-check limits from {@code fxcheck.policy.*}, with overrides per pair. */
@ConfigurationProperties(prefix = "fxcheck.policy")
public record QuoteCheckPolicyProperties(
    @DefaultValue("20") int maxSpreadBps,
    @DefaultValue("100") int maxDeviationBps,
    @DefaultValue("5m") Duration maxQuoteAge,
    @DefaultValue("4") int maxReferenceAgeDays,
    @DefaultValue Map<String, PairPolicyProperties> pairs) {

  public QuoteCheckPolicyProperties {
    requireZeroOrPositive(maxSpreadBps, "maxSpreadBps");
    requireZeroOrPositive(maxDeviationBps, "maxDeviationBps");
    Objects.requireNonNull(maxQuoteAge, "maxQuoteAge");
    if (maxQuoteAge.isNegative()) {
      throw new IllegalArgumentException("maxQuoteAge must be zero or positive");
    }
    requireZeroOrPositive(maxReferenceAgeDays, "maxReferenceAgeDays");
    pairs = Map.copyOf(Objects.requireNonNull(pairs, "pairs"));
  }

  private static void requireZeroOrPositive(int value, String name) {
    if (value < 0) {
      throw new IllegalArgumentException(name + " must be zero or positive");
    }
  }

  public QuoteCheckPolicy toPolicy() {
    return new QuoteCheckPolicy(maxSpreadBps, maxDeviationBps, maxQuoteAge, maxReferenceAgeDays);
  }

  /** Keys are read by {@link CurrencyPair#parse}. A pair configured twice is rejected. */
  public Map<CurrencyPair, QuoteCheckPolicy> toPairPolicies() {
    Map<CurrencyPair, QuoteCheckPolicy> policies = new HashMap<>();
    pairs.forEach((text, limits) -> {
      CurrencyPair pair = CurrencyPair.parse(text);
      if (policies.put(pair, pairPolicy(text, limits)) != null) {
        throw new IllegalArgumentException(
            "fxcheck.policy.pairs has more than one entry for "
                + pair.base().getCurrencyCode()
                + pair.quote().getCurrencyCode());
      }
    });
    return Map.copyOf(policies);
  }

  private QuoteCheckPolicy pairPolicy(String text, PairPolicyProperties limits) {
    try {
      return limits.toPolicy(this);
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException(
          "fxcheck.policy.pairs." + text + ": " + ex.getMessage(), ex);
    }
  }
}
