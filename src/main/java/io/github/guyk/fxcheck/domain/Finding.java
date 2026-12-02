package io.github.guyk.fxcheck.domain;

import java.util.Objects;

/** One rule that a quote check failed. */
public record Finding(Code code, Severity severity, String message) {

  public Finding {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(severity, "severity");
    Objects.requireNonNull(message, "message");
    if (message.isBlank()) {
      throw new IllegalArgumentException("message must not be blank");
    }
  }

  /** Rule that produced a finding. */
  public enum Code {
    NON_POSITIVE_PRICE,
    CROSSED_OR_LOCKED,
    SPREAD_TOO_WIDE,
    DEVIATION_TOO_LARGE,
    STALE_QUOTE,
    FUTURE_QUOTE,
    STALE_REFERENCE
  }

  /** How serious a finding is. PASS is not a finding. */
  public enum Severity {
    WARN,
    FAIL
  }
}
