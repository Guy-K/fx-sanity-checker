package io.github.guyk.fxcheck.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Body of {@code POST /api/v1/quotes/check-batch}. */
public record CheckQuotesRequest(
    @Size(min = 1, max = MAX_QUOTES, message = "must hold between {min} and {max} quotes")
        List<@NotNull(message = "must not be null") @Valid CheckQuoteRequest> quotes) {

  static final int MAX_QUOTES = 100;

  /**
   * A missing list is read as an empty one. Keeps one quote past the limit, which is enough for
   * {@code @Size} to reject the list. That bounds validation and the error body only: the JSON has
   * already been read into memory, so it does not cap the size of a request.
   */
  public CheckQuotesRequest {
    quotes = Collections.unmodifiableList(upToOnePastTheLimit(quotes));
  }

  private static List<CheckQuoteRequest> upToOnePastTheLimit(List<CheckQuoteRequest> quotes) {
    if (quotes == null) {
      return List.of();
    }
    return new ArrayList<>(quotes.subList(0, Math.min(quotes.size(), MAX_QUOTES + 1)));
  }
}
