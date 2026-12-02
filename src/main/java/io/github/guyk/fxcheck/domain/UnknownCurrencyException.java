package io.github.guyk.fxcheck.domain;

/** A cross rate needed a currency that is not the base and not in the rate map. */
public final class UnknownCurrencyException extends DomainException {

  private static final long serialVersionUID = 1L;

  public UnknownCurrencyException(String message) {
    super(message);
  }
}
