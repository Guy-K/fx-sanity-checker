package io.github.guyk.fxcheck.domain;

/** A currency pair was missing, malformed, unknown, or the same currency twice. */
public final class InvalidCurrencyPairException extends DomainException {

  private static final long serialVersionUID = 1L;

  public InvalidCurrencyPairException(String message) {
    super(message);
  }

  public InvalidCurrencyPairException(String message, Throwable cause) {
    super(message, cause);
  }
}
