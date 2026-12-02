package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.CurrencyPair;
import io.github.guyk.fxcheck.domain.Quote;
import io.github.guyk.fxcheck.domain.QuoteCheckResult;
import io.github.guyk.fxcheck.domain.QuoteChecker;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Checks one quote against the EUR reference book. The pair's base is not used as the Frankfurter
 * base, so a cross pair and {@code GET /rates/cross} share one rate book.
 */
@RestController
@RequestMapping("/api/v1/quotes")
public final class QuotesController {

  private final ReferenceRateProvider rates;
  private final QuoteChecker checker;

  public QuotesController(ReferenceRateProvider rates, QuoteChecker checker) {
    this.rates = Objects.requireNonNull(rates, "rates");
    this.checker = Objects.requireNonNull(checker, "checker");
  }

  @PostMapping(path = "/check", consumes = MediaType.APPLICATION_JSON_VALUE)
  public QuoteCheckResult check(@Valid @RequestBody CheckQuoteRequest request) {
    CurrencyPair pair = CurrencyPair.parse(request.pair());
    ReferenceRates reference = rates.latest(RatesController.EUR);
    Quote quote = new Quote(pair, request.bid(), request.ask(), request.timestamp());
    return checker.check(quote, reference);
  }
}
