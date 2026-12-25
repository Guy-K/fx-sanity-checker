package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reference rates and cross rates. The cross is always taken through EUR. */
@RestController
@RequestMapping("/api/v1/rates")
public final class RatesController {

  /** ECB reference rates are quoted against the euro. */
  static final Currency EUR = Currency.getInstance("EUR");

  private final ReferenceRateProvider rates;

  public RatesController(ReferenceRateProvider rates) {
    this.rates = Objects.requireNonNull(rates, "rates");
  }

  @GetMapping("/latest")
  public LatestRatesResponse latest(@Valid LatestRatesQuery query) {
    return LatestRatesResponse.from(rates.latest(currency(query.base())));
  }

  /** The rates that applied on a day, with the date they were published. */
  @GetMapping("/daily")
  public DailyRatesResponse daily(@Valid DailyRatesQuery query) {
    LocalDate date = LocalDate.parse(query.date());
    return DailyRatesResponse.from(date, rates.on(date, currency(query.base())));
  }

  @GetMapping("/cross")
  public CrossRateResponse cross(@Valid CrossRateQuery query) {
    Currency from = currency(query.from());
    Currency to = currency(query.to());
    ReferenceRates reference = rates.latest(EUR);
    return new CrossRateResponse(
        EUR.getCurrencyCode(),
        from.getCurrencyCode(),
        to.getCurrencyCode(),
        reference.crossRate(from, to),
        reference.date());
  }

  private static Currency currency(String code) {
    return Currency.getInstance(code.toUpperCase(Locale.ROOT));
  }
}
