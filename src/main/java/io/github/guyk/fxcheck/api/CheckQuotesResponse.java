package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.QuoteCheckResult;
import java.util.List;

/** One result per quote, in the order the quotes were sent. */
public record CheckQuotesResponse(List<QuoteCheckResult> results) {

  public CheckQuotesResponse {
    results = List.copyOf(results);
  }
}
