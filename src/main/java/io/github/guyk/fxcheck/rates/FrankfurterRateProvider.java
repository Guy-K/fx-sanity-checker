package io.github.guyk.fxcheck.rates;

import io.github.guyk.fxcheck.domain.InvalidReferenceRateException;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import io.github.guyk.fxcheck.domain.ReferenceRatesUnavailableException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Loads ECB reference rates from Frankfurter {@code /latest?from=} and keeps one entry per base
 * currency for 15 minutes. The base URL is the configured one; the currency only selects the query
 * parameter.
 */
public final class FrankfurterRateProvider implements ReferenceRateProvider {

  static final Duration CACHE_TTL = Duration.ofMinutes(15);
  private static final String UNAVAILABLE = "Reference rates are unavailable";

  private final RestClient restClient;
  private final URI baseUrl;
  private final Clock clock;
  private final Map<Currency, CacheEntry> cache = new ConcurrentHashMap<>();

  public FrankfurterRateProvider(RestClient restClient, URI baseUrl, Clock clock) {
    this.restClient = Objects.requireNonNull(restClient, "restClient");
    this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public ReferenceRates latest(Currency base) {
    Objects.requireNonNull(base, "base");
    Instant now = clock.instant();
    CacheEntry cached = cache.get(base);
    if (cached != null && fresh(cached, now)) {
      return cached.rates();
    }
    ReferenceRates rates = fetch(base);
    cache.put(base, new CacheEntry(rates, now));
    return rates;
  }

  private ReferenceRates fetch(Currency base) {
    try {
      FrankfurterLatestResponse body =
          restClient.get().uri(latestUri(base)).retrieve().body(FrankfurterLatestResponse.class);
      return toRates(base, body);
    } catch (RestClientException | HttpMessageConversionException ex) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE, ex);
    }
  }

  private URI latestUri(Currency base) {
    return UriComponentsBuilder.fromUri(baseUrl)
        .pathSegment("latest")
        .queryParam("from", base.getCurrencyCode())
        .build()
        .toUri();
  }

  private static ReferenceRates toRates(Currency requested, FrankfurterLatestResponse body) {
    if (body == null
        || body.base() == null
        || body.date() == null
        || body.rates() == null
        || body.rates().isEmpty()) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE);
    }
    Currency base = currency(body.base());
    if (!base.equals(requested)) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE);
    }
    LocalDate date = date(body.date());
    Map<Currency, BigDecimal> rates = new LinkedHashMap<>();
    for (Map.Entry<String, BigDecimal> entry : body.rates().entrySet()) {
      if (entry.getValue() == null) {
        throw new ReferenceRatesUnavailableException(UNAVAILABLE);
      }
      rates.put(currency(entry.getKey()), entry.getValue());
    }
    try {
      return new ReferenceRates(base, date, rates);
    } catch (InvalidReferenceRateException ex) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE, ex);
    }
  }

  private static Currency currency(String code) {
    try {
      return Currency.getInstance(code.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE, ex);
    }
  }

  private static LocalDate date(String text) {
    try {
      return LocalDate.parse(text);
    } catch (DateTimeParseException ex) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE, ex);
    }
  }

  private static boolean fresh(CacheEntry entry, Instant now) {
    return entry.fetchedAt().plus(CACHE_TTL).isAfter(now);
  }

  private record CacheEntry(ReferenceRates rates, Instant fetchedAt) {}
}
