package io.github.guyk.fxcheck.config;

import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Quote-check limits from {@code fxcheck.policy.*}. */
@ConfigurationProperties(prefix = "fxcheck.policy")
public record QuoteCheckPolicyProperties(
    @DefaultValue("20") int maxSpreadBps,
    @DefaultValue("100") int maxDeviationBps,
    @DefaultValue("5m") Duration maxQuoteAge,
    @DefaultValue("4") int maxReferenceAgeDays) {

  public QuoteCheckPolicyProperties {
    Objects.requireNonNull(maxQuoteAge, "maxQuoteAge");
  }

  public QuoteCheckPolicy toPolicy() {
    return new QuoteCheckPolicy(maxSpreadBps, maxDeviationBps, maxQuoteAge, maxReferenceAgeDays);
  }
}
