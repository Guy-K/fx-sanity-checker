package io.github.guyk.fxcheck.rates;

import io.github.guyk.fxcheck.domain.InvalidReferenceRateException;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import io.github.guyk.fxcheck.domain.ReferenceRatesUnavailableException;
import io.github.guyk.fxcheck.domain.UnknownCurrencyException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Loads ECB reference rates from Frankfurter {@code /latest?from=} and {@code /{date}?from=}, and
 * keeps each book for 15 minutes: the latest one per base currency, and the {@value
 * #MAX_CACHED_DAYS} used last of the dated ones. The base URL is the configured one; the request
 * only selects the date and the query parameter.
 */
public final class FrankfurterRateProvider implements ReferenceRateProvider {

  static final Duration CACHE_TTL = Duration.ofMinutes(15);
  static final int MAX_CACHED_DAYS = 100;

  /** The currency that the ECB quotes against, so it has a book for every date. */
  private static final Currency EUR = Currency.getInstance("EUR");

  private static final String UNAVAILABLE = "Reference rates are unavailable";

  private final RestClient restClient;
  private final URI baseUrl;
  private final Clock clock;
  private final Map<Currency, CacheEntry> latest = new ConcurrentHashMap<>();
  private final Map<DayAndBase, CacheEntry> days = Collections.synchronizedMap(new RecentDays());

  public FrankfurterRateProvider(RestClient restClient, URI baseUrl, Clock clock) {
    this.restClient = Objects.requireNonNull(restClient, "restClient");
    this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public ReferenceRates latest(Currency base) {
    Objects.requireNonNull(base, "base");
    return cached(latest, base, () -> fetch("latest", base));
  }

  @Override
  public ReferenceRates on(LocalDate date, Currency base) {
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(base, "base");
    return cached(days, new DayAndBase(date, base), () -> fetchDay(date, base));
  }

  private <K> ReferenceRates cached(
      Map<K, CacheEntry> cache, K key, Supplier<ReferenceRates> fetch) {
    Instant now = clock.instant();
    CacheEntry cached = cache.get(key);
    if (cached != null && fresh(cached, now)) {
      return cached.rates();
    }
    ReferenceRates rates = fetch.get();
    cache.put(key, new CacheEntry(rates, now));
    return rates;
  }

  /** Frankfurter answers 404 for a base that has no rate on the date. */
  private ReferenceRates fetchDay(LocalDate date, Currency base) {
    ReferenceRates rates;
    try {
      rates = fetch(date.toString(), base);
    } catch (ReferenceRatesUnavailableException ex) {
      if (ex.getCause() instanceof HttpClientErrorException.NotFound && !base.equals(EUR)) {
        throw new UnknownCurrencyException(
            "No reference rate for " + base.getCurrencyCode() + " on " + date);
      }
      throw ex;
    }
    if (rates.date().isAfter(date)) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE);
    }
    return rates;
  }

  private ReferenceRates fetch(String day, Currency base) {
    try {
      FrankfurterRatesResponse body =
          restClient.get().uri(uri(day, base)).retrieve().body(FrankfurterRatesResponse.class);
      return toRates(base, body);
    } catch (RestClientException | HttpMessageConversionException ex) {
      throw new ReferenceRatesUnavailableException(UNAVAILABLE, ex);
    }
  }

  private URI uri(String day, Currency base) {
    return UriComponentsBuilder.fromUri(baseUrl)
        .pathSegment(day)
        .queryParam("from", base.getCurrencyCode())
        .build()
        .toUri();
  }

  private static ReferenceRates toRates(Currency requested, FrankfurterRatesResponse body) {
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

  private record DayAndBase(LocalDate date, Currency base) {}

  /** Drops the entry that was used longest ago when it is full. */
  private static final class RecentDays extends LinkedHashMap<DayAndBase, CacheEntry> {

    private static final long serialVersionUID = 1L;

    private RecentDays() {
      super(16, 0.75f, true);
    }

    @Override
    protected boolean removeEldestEntry(Map.Entry<DayAndBase, CacheEntry> eldest) {
      return size() > MAX_CACHED_DAYS;
    }
  }
}
