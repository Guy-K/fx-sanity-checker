package io.github.guyk.fxcheck.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** A cross rate through the euro, on the reference date. */
public record CrossRateResponse(
    String base, String from, String to, BigDecimal rate, LocalDate date) {

  public CrossRateResponse {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(rate, "rate");
    Objects.requireNonNull(date, "date");
  }
}
