package io.github.guyk.fxcheck.domain;

/** A stored reference rate was zero or negative. */
public final class InvalidReferenceRateException extends DomainException {

  private static final long serialVersionUID = 1L;

  public InvalidReferenceRateException(String message) {
    super(message);
  }
}
