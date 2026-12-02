package io.github.guyk.fxcheck.api;

import java.util.Objects;

/** One field that failed bean validation. The message is the constraint text, not a stack trace. */
public record FieldViolation(String field, String message) {

  public FieldViolation {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(message, "message");
  }
}
