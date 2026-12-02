package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.ReferenceRates;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Latest reference rates, with currency codes as strings. */
public record LatestRatesResponse(String base, LocalDate date, Map<String, BigDecimal> rates) {

  public LatestRatesResponse {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(date, "date");
    rates = Map.copyOf(Objects.requireNonNull(rates, "rates"));
  }

  static LatestRatesResponse from(ReferenceRates reference) {
    Map<String, BigDecimal> rates = new LinkedHashMap<>();
    for (Map.Entry<Currency, BigDecimal> entry : reference.rates().entrySet()) {
      rates.put(entry.getKey().getCurrencyCode(), entry.getValue());
    }
    return new LatestRatesResponse(reference.base().getCurrencyCode(), reference.date(), rates);
  }
}
