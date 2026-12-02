package io.github.guyk.fxcheck.domain;

/**
 * Reference rates could not be fetched or read. This is an upstream failure, not a client error, so
 * it is not a {@link DomainException}. The message must not include the upstream payload.
 */
public final class ReferenceRatesUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ReferenceRatesUnavailableException(String message) {
    super(message);
  }

  public ReferenceRatesUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
