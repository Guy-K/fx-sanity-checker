package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.ReferenceRates;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

/**
 * Reference rates that applied on {@code requestedDate}. {@code date} is the day they were
 * published, which is earlier when the requested day had no publication.
 */
public record DailyRatesResponse(
    String base, LocalDate requestedDate, LocalDate date, Map<String, BigDecimal> rates) {

  public DailyRatesResponse {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(requestedDate, "requestedDate");
    Objects.requireNonNull(date, "date");
    rates = Map.copyOf(Objects.requireNonNull(rates, "rates"));
  }

  static DailyRatesResponse from(LocalDate requestedDate, ReferenceRates reference) {
    LatestRatesResponse book = LatestRatesResponse.from(reference);
    return new DailyRatesResponse(book.base(), requestedDate, book.date(), book.rates());
  }
}
