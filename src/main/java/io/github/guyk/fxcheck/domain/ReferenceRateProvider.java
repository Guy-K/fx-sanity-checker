package io.github.guyk.fxcheck.domain;

import java.util.Currency;

/** Supplies ECB reference rates quoted against a base currency. */
public interface ReferenceRateProvider {

  /**
   * Latest reference rates for {@code base}. The result may be cached briefly. A failure to fetch
   * or read the rates throws {@link ReferenceRatesUnavailableException}.
   */
  ReferenceRates latest(Currency base);
}
