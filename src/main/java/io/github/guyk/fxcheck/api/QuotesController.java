package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.CurrencyPair;
import io.github.guyk.fxcheck.domain.Finding;
import io.github.guyk.fxcheck.domain.Quote;
import io.github.guyk.fxcheck.domain.QuoteCheckResult;
import io.github.guyk.fxcheck.domain.QuoteChecker;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Checks quotes against the EUR reference book. The pair's base is not used as the Frankfurter
 * base, so a cross pair and {@code GET /rates/cross} share one rate book.
 */
@RestController
@RequestMapping("/api/v1/quotes")
public final class QuotesController {

  private static final Logger LOG = LoggerFactory.getLogger(QuotesController.class);

  private final ReferenceRateProvider rates;
  private final QuoteChecker checker;

  public QuotesController(ReferenceRateProvider rates, QuoteChecker checker) {
    this.rates = Objects.requireNonNull(rates, "rates");
    this.checker = Objects.requireNonNull(checker, "checker");
  }

  @PostMapping(path = "/check", consumes = MediaType.APPLICATION_JSON_VALUE)
  public QuoteCheckResult check(@Valid @RequestBody CheckQuoteRequest request) {
    return checkAll(List.of(request)).getFirst();
  }

  @PostMapping(path = "/check-batch", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CheckQuotesResponse checkBatch(@Valid @RequestBody CheckQuotesRequest request) {
    return new CheckQuotesResponse(checkAll(request.quotes()));
  }

  @GetMapping("/limits")
  public QuoteLimitsResponse limits(@Valid QuoteLimitsQuery query) {
    CurrencyPair pair = CurrencyPair.parse(query.pair());
    return QuoteLimitsResponse.of(pair, checker.policyFor(pair));
  }

  /** Every quote uses the same book. Nothing is logged unless all of them could be checked. */
  private List<QuoteCheckResult> checkAll(List<CheckQuoteRequest> requests) {
    List<Quote> quotes = requests.stream().map(QuotesController::quote).toList();
    ReferenceRates reference = rates.latest(RatesController.EUR);
    List<QuoteCheckResult> results =
        quotes.stream().map(quote -> checker.check(quote, reference)).toList();
    for (int i = 0; i < results.size(); i++) {
      log(quotes.get(i).pair(), results.get(i));
    }
    return results;
  }

  private static Quote quote(CheckQuoteRequest request) {
    return new Quote(
        CurrencyPair.parse(request.pair()), request.bid(), request.ask(), request.timestamp());
  }

  /**
   * The values are in the message for the plain console format, which leaves key-value pairs out,
   * and are key-value pairs for the structured formats. The pair is the parsed one and the prices
   * are left out, so no request text is logged.
   */
  private static void log(CurrencyPair pair, QuoteCheckResult result) {
    String code = pair.base().getCurrencyCode() + pair.quote().getCurrencyCode();
    List<Finding.Code> findings = result.findings().stream().map(Finding::code).toList();
    LOG.atInfo()
        .addKeyValue("pair", code)
        .addKeyValue("status", result.status())
        .addKeyValue("findings", findings)
        .addKeyValue("spreadBps", result.spreadBps())
        .addKeyValue("deviationBps", result.deviationBps())
        .log(
            "Quote checked: pair={} status={} findings={} spreadBps={} deviationBps={}",
            code,
            result.status(),
            findings,
            result.spreadBps(),
            result.deviationBps());
  }
}
