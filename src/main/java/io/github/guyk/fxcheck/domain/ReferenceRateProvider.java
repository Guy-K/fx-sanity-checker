package io.github.guyk.fxcheck.domain;

import java.time.LocalDate;
import java.util.Currency;

/** Supplies ECB reference rates quoted against a base currency. */
public interface ReferenceRateProvider {

  /**
   * Latest reference rates for {@code base}. The result may be cached briefly. A failure to fetch
   * or read the rates throws {@link ReferenceRatesUnavailableException}.
   */
  ReferenceRates latest(Currency base);

  /**
   * The reference rates for {@code base} that applied on {@code date}. For a day without a
   * publication, such as a weekend, these are the last ones before it, with their own date. A base
   * without a rate on that day throws {@link UnknownCurrencyException}; a failure throws {@link
   * ReferenceRatesUnavailableException}.
   */
  ReferenceRates on(LocalDate date, Currency base);
}
