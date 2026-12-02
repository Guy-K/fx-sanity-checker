package io.github.guyk.fxcheck.domain;

/** Base for failures that callers can map to a client error. */
public abstract sealed class DomainException extends RuntimeException
    permits InvalidCurrencyPairException, InvalidReferenceRateException, UnknownCurrencyException {

  private static final long serialVersionUID = 1L;

  protected DomainException(String message) {
    super(message);
  }

  protected DomainException(String message, Throwable cause) {
    super(message, cause);
  }
}
