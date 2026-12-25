package io.github.guyk.fxcheck.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Map;
import java.util.Objects;

/**
 * ECB-style reference rates quoted against one base currency. The base is not an entry in the map.
 * Every stored rate is positive.
 */
public record ReferenceRates(Currency base, LocalDate date, Map<Currency, BigDecimal> rates) {

  private static final int CROSS_RATE_SCALE = 6;

  public ReferenceRates {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(date, "date");
    rates = Map.copyOf(Objects.requireNonNull(rates, "rates"));
    for (Map.Entry<Currency, BigDecimal> entry : rates.entrySet()) {
      if (entry.getValue().signum() <= 0) {
        throw new InvalidReferenceRateException(
            "Reference rate for " + entry.getKey().getCurrencyCode() + " must be positive");
      }
    }
  }

  /**
   * {@link #unroundedCrossRate} at scale 6, half-even, for display. A result that rounds to zero is
   * rejected. Compare quotes with the unrounded rate: scale 6 leaves IDR/USD two significant
   * digits.
   */
  public BigDecimal crossRate(Currency from, Currency to) {
    BigDecimal rate =
        unroundedCrossRate(from, to).setScale(CROSS_RATE_SCALE, RoundingMode.HALF_EVEN);
    if (rate.signum() <= 0) {
      throw new InvalidReferenceRateException(
          "Reference rate for "
              + from.getCurrencyCode()
              + "/"
              + to.getCurrencyCode()
              + " rounds to zero");
    }
    return rate;
  }

  /**
   * Units of {@code to} per one unit of {@code from}. When {@code from} is the base this is the
   * stored rate; when {@code to} is the base it is the reciprocal; otherwise it is {@code rates[to]
   * / rates[from]}. Division uses {@link MathContext#DECIMAL64}.
   */
  public BigDecimal unroundedCrossRate(Currency from, Currency to) {
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    if (from.equals(base)) {
      return rate(to);
    }
    if (to.equals(base)) {
      return BigDecimal.ONE.divide(rate(from), MathContext.DECIMAL64);
    }
    return rate(to).divide(rate(from), MathContext.DECIMAL64);
  }

  private BigDecimal rate(Currency currency) {
    BigDecimal value = rates.get(currency);
    if (value == null) {
      throw new UnknownCurrencyException("No reference rate for " + currency.getCurrencyCode());
    }
    return value;
  }
}
