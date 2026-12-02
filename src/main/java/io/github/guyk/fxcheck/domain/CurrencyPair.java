package io.github.guyk.fxcheck.domain;

import java.util.Currency;
import java.util.Locale;
import java.util.Objects;

/** Two different ISO 4217 currencies, base then quote, as in EURUSD. */
public record CurrencyPair(Currency base, Currency quote) {

  private static final int CODE_LENGTH = 3;

  public CurrencyPair {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(quote, "quote");
    if (base.equals(quote)) {
      throw new InvalidCurrencyPairException("Currencies in a pair must differ");
    }
  }

  /**
   * Accepts {@code EURUSD} and {@code EUR/USD}. Matching is case-insensitive. The same currency
   * twice, an unknown ISO 4217 code, or any other shape is rejected.
   */
  public static CurrencyPair parse(String text) {
    if (text == null || text.isBlank()) {
      throw new InvalidCurrencyPairException("Currency pair is required");
    }
    String normalized = text.toUpperCase(Locale.ROOT);
    if (normalized.length() == CODE_LENGTH * 2 && normalized.indexOf('/') < 0) {
      return new CurrencyPair(
          currency(normalized.substring(0, CODE_LENGTH)),
          currency(normalized.substring(CODE_LENGTH)));
    }
    if (normalized.length() == CODE_LENGTH * 2 + 1 && normalized.charAt(CODE_LENGTH) == '/') {
      return new CurrencyPair(
          currency(normalized.substring(0, CODE_LENGTH)),
          currency(normalized.substring(CODE_LENGTH + 1)));
    }
    throw new InvalidCurrencyPairException("Currency pair must look like EURUSD or EUR/USD");
  }

  private static Currency currency(String code) {
    try {
      return Currency.getInstance(code);
    } catch (IllegalArgumentException ex) {
      throw new InvalidCurrencyPairException("Unknown currency: " + code, ex);
    }
  }
}
