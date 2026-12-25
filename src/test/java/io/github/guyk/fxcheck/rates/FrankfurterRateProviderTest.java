package io.github.guyk.fxcheck.rates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.guyk.fxcheck.domain.ReferenceRates;
import io.github.guyk.fxcheck.domain.ReferenceRatesUnavailableException;
import io.github.guyk.fxcheck.domain.UnknownCurrencyException;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class FrankfurterRateProviderTest {

  private static final String BASE = "https://api.frankfurter.dev/v1";
  private static final URI BASE_URL = URI.create(BASE);
  private static final Instant START = Instant.parse("2026-12-02T12:00:00Z");
  private static final String UPSTREAM_BODY = "{\"upstream\":\"do-not-leak\"}";
  private static final String FIXTURE = fixture("latest-eur.json");

  private static final Currency EUR = Currency.getInstance("EUR");
  private static final Currency USD = Currency.getInstance("USD");
  private static final Currency GBP = Currency.getInstance("GBP");
  private static final Currency IDR = Currency.getInstance("IDR");
  private static final Currency CAD = Currency.getInstance("CAD");

  private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 18);
  private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 20);

  private AdjustableClock clock;
  private MockRestServiceServer server;
  private FrankfurterRateProvider provider;

  @BeforeEach
  void setUp() {
    clock = new AdjustableClock(START);
    RestClient.Builder builder = FrankfurterClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    provider = new FrankfurterRateProvider(builder.build(), BASE_URL, clock);
  }

  @Test
  void latest_whenFrankfurterReturnsRates_mapsTheSavedFixture() {
    expect(EUR, FIXTURE);

    ReferenceRates rates = provider.latest(EUR);

    assertThat(rates.base()).isEqualTo(EUR);
    assertThat(rates.date()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(rates.rates()).hasSize(29).doesNotContainKey(EUR);
    assertThat(rates.crossRate(EUR, USD)).isEqualTo(new BigDecimal("1.090700"));
    assertThat(rates.crossRate(EUR, GBP)).isEqualTo(new BigDecimal("0.835430"));
    assertThat(rates.crossRate(EUR, CAD)).isEqualTo(new BigDecimal("1.555000"));
    assertThat(rates.crossRate(EUR, IDR)).isEqualTo(new BigDecimal("20026.070000"));
    server.verify();
  }

  @Test
  void latest_withinFifteenMinutes_doesNotCallFrankfurterAgain() {
    expect(EUR, FIXTURE);

    ReferenceRates first = provider.latest(EUR);
    clock.advance(Duration.ofMinutes(15).minusNanos(1));
    ReferenceRates second = provider.latest(EUR);

    assertThat(second).isEqualTo(first);
    server.verify();
  }

  @Test
  void latest_afterFifteenMinutes_fetchesAgainAndCachesTheNewEntry() {
    expect(EUR, FIXTURE);
    expect(EUR, FIXTURE);

    provider.latest(EUR);
    clock.advance(Duration.ofMinutes(15));
    ReferenceRates refreshed = provider.latest(EUR);
    ReferenceRates cached = provider.latest(EUR);

    assertThat(cached).isEqualTo(refreshed);
    assertThat(refreshed.date()).isEqualTo(LocalDate.of(2026, 12, 1));
    server.verify();
  }

  @Test
  void latest_cachesEachBaseSeparately() {
    expect(EUR, FIXTURE);
    expect(USD, usdBook());

    ReferenceRates euros = provider.latest(EUR);
    ReferenceRates dollars = provider.latest(USD);
    assertThat(provider.latest(EUR)).isEqualTo(euros);
    assertThat(provider.latest(USD)).isEqualTo(dollars);

    assertThat(dollars.base()).isEqualTo(USD);
    assertThat(dollars.date()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(dollars.crossRate(USD, EUR)).isEqualTo(new BigDecimal("0.916800"));
    server.verify();
  }

  @Test
  void latest_whenFrankfurterReturns5xx_throwsUnavailableAndDoesNotCache() {
    server
        .expect(requestTo(url(EUR)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withServerError().body(UPSTREAM_BODY).contentType(MediaType.APPLICATION_JSON));
    expect(EUR, FIXTURE);

    assertUnavailable(() -> provider.latest(EUR));
    assertThat(provider.latest(EUR).base()).isEqualTo(EUR);
    server.verify();
  }

  @Test
  void latest_whenTheRequestTimesOut_throwsUnavailable() {
    server
        .expect(requestTo(url(EUR)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withException(new SocketTimeoutException("Read timed out")));

    assertThatThrownBy(() -> provider.latest(EUR))
        .isInstanceOf(ReferenceRatesUnavailableException.class)
        .hasMessage("Reference rates are unavailable")
        .hasMessageNotContaining("Read timed out")
        .cause()
        .isInstanceOf(RestClientException.class)
        .hasCauseInstanceOf(SocketTimeoutException.class);
    server.verify();
  }

  @Test
  void latest_whenTheBodyIsNotJson_throwsUnavailable() {
    server
        .expect(requestTo(url(EUR)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess("{\"base\":", MediaType.APPLICATION_JSON));

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenTheBodyIsEmpty_throwsUnavailable() {
    server
        .expect(requestTo(url(EUR)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenTheDateOrRatesAreMissing_throwsUnavailable() {
    respond(EUR, "{\"base\":\"EUR\",\"date\":null,\"rates\":{\"USD\":1.1}}");
    respond(GBP, "{\"base\":\"GBP\",\"date\":\"2026-12-01\",\"rates\":null}");

    assertUnavailable(() -> provider.latest(EUR));
    assertUnavailable(() -> provider.latest(GBP));
    server.verify();
  }

  @Test
  void latest_whenTheRateBookIsEmpty_throwsUnavailableAndDoesNotCache() {
    respond(EUR, "{\"base\":\"EUR\",\"date\":\"2026-12-01\",\"rates\":{}}");
    expect(EUR, FIXTURE);

    assertUnavailable(() -> provider.latest(EUR));
    assertThat(provider.latest(EUR).base()).isEqualTo(EUR);
    server.verify();
  }

  @Test
  void latest_whenARateValueIsMissing_throwsUnavailable() {
    respond(EUR, "{\"base\":\"EUR\",\"date\":\"2026-12-01\",\"rates\":{\"USD\":null}}");

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenTheBaseCurrencyIsMissing_throwsUnavailable() {
    respond(EUR, "{\"amount\":1.0,\"date\":\"2026-12-01\",\"rates\":{\"USD\":1.09}}");

    assertThatThrownBy(() -> provider.latest(EUR))
        .isInstanceOf(ReferenceRatesUnavailableException.class)
        .hasMessage("Reference rates are unavailable")
        .hasNoCause();
    server.verify();
  }

  @Test
  void latest_whenTheBaseCurrencyIsUnknown_throwsUnavailable() {
    respond(EUR, "{\"base\":\"XYZ\",\"date\":\"2026-12-01\",\"rates\":{\"USD\":1.1}}");

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenARateCurrencyIsUnknown_throwsUnavailable() {
    respond(EUR, "{\"base\":\"EUR\",\"date\":\"2026-12-01\",\"rates\":{\"ABC\":1.2}}");

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenTheResponseBaseDiffersFromTheRequest_throwsUnavailable() {
    respond(EUR, "{\"base\":\"USD\",\"date\":\"2026-12-01\",\"rates\":{\"EUR\":0.92}}");

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenTheDateIsNotADate_throwsUnavailable() {
    respond(EUR, "{\"base\":\"EUR\",\"date\":\"yesterday\",\"rates\":{\"USD\":1.1}}");

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenARateIsNotPositive_throwsUnavailable() {
    respond(EUR, "{\"base\":\"EUR\",\"date\":\"2026-12-01\",\"rates\":{\"USD\":0}}");

    assertUnavailable(() -> provider.latest(EUR));
    server.verify();
  }

  @Test
  void latest_whenTheBaseCodeIsLowerCase_mapsIt() {
    respond(EUR, "{\"base\":\"eur\",\"date\":\"2026-12-01\",\"rates\":{\"usd\":1.25}}");

    ReferenceRates rates = provider.latest(EUR);

    assertThat(rates.base()).isEqualTo(EUR);
    assertThat(rates.crossRate(EUR, USD)).isEqualTo(new BigDecimal("1.250000"));
    server.verify();
  }

  @Test
  void latest_whenTheBaseUrlHasATrailingSlash_requestsTheLatestPath() {
    RestClient.Builder builder = FrankfurterClient.builder();
    MockRestServiceServer localServer = MockRestServiceServer.bindTo(builder).build();
    FrankfurterRateProvider slashProvider =
        new FrankfurterRateProvider(builder.build(), URI.create(BASE + "/"), clock);
    localServer
        .expect(requestTo(url(EUR)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(FIXTURE, MediaType.APPLICATION_JSON));

    assertThat(slashProvider.latest(EUR).base()).isEqualTo(EUR);
    localServer.verify();
  }

  @Test
  void latest_rejectsANullCurrency() {
    assertThatThrownBy(() -> provider.latest(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void on_aSunday_returnsTheBookOfTheFridayBefore() {
    expect(SUNDAY, EUR, fixture("2026-12-20-eur.json"));

    ReferenceRates rates = provider.on(SUNDAY, EUR);

    assertThat(rates.base()).isEqualTo(EUR);
    assertThat(rates.date()).isEqualTo(FRIDAY);
    assertThat(rates.rates()).hasSize(29).doesNotContainKey(EUR);
    server.verify();
  }

  @Test
  void on_includesCurrenciesThatNoLongerExist() {
    LocalDate firstDay = LocalDate.of(1999, 1, 4);
    expect(
        firstDay,
        EUR,
        "{\"base\":\"EUR\",\"date\":\"1999-01-04\",\"rates\":{\"CYP\":0.58231,\"USD\":1.1789}}");

    assertThat(provider.on(firstDay, EUR).rates())
        .containsOnlyKeys(Currency.getInstance("CYP"), USD);
    server.verify();
  }

  @Test
  void on_cachesEachDayAndBaseForFifteenMinutes() {
    expect(SUNDAY, EUR, book("EUR"));
    expect(FRIDAY, EUR, book("EUR"));
    expect(SUNDAY, USD, book("USD"));
    expect(EUR, FIXTURE);
    expect(SUNDAY, EUR, book("EUR"));

    ReferenceRates first = provider.on(SUNDAY, EUR);
    provider.on(FRIDAY, EUR);
    provider.on(SUNDAY, USD);
    provider.latest(EUR);
    clock.advance(Duration.ofMinutes(15).minusNanos(1));
    assertThat(provider.on(SUNDAY, EUR)).isSameAs(first);
    clock.advance(Duration.ofNanos(1));
    assertThat(provider.on(SUNDAY, EUR)).isNotSameAs(first);
    server.verify();
  }

  @Test
  void on_keepsTheHundredDaysUsedLast() {
    LocalDate start = LocalDate.of(2020, 1, 1);
    for (int day = 0; day < 101; day++) {
      expect(start.plusDays(day), EUR, bookOn(start.plusDays(day)));
    }
    expect(start.plusDays(1), EUR, bookOn(start.plusDays(1)));

    for (int day = 0; day < 100; day++) {
      provider.on(start.plusDays(day), EUR);
    }
    provider.on(start, EUR);
    provider.on(start.plusDays(100), EUR);
    provider.on(start, EUR);
    provider.on(start.plusDays(1), EUR);

    server.verify();
  }

  @Test
  void on_whenFrankfurterHasNoRatesForTheBase_throwsUnknownCurrency() {
    notFound(FRIDAY, GBP);

    assertThatThrownBy(() -> provider.on(FRIDAY, GBP))
        .isInstanceOf(UnknownCurrencyException.class)
        .hasMessage("No reference rate for GBP on 2026-12-18");
    server.verify();
  }

  @Test
  void on_whenFrankfurterHasNoRatesForTheEuro_throwsUnavailable() {
    notFound(FRIDAY, EUR);

    assertUnavailable(() -> provider.on(FRIDAY, EUR));
    server.verify();
  }

  @Test
  void on_whenFrankfurterReturns5xx_throwsUnavailableAndDoesNotCache() {
    server.expect(requestTo(url(FRIDAY, EUR))).andRespond(withServerError().body(UPSTREAM_BODY));
    expect(FRIDAY, EUR, book("EUR"));

    assertUnavailable(() -> provider.on(FRIDAY, EUR));
    assertThat(provider.on(FRIDAY, EUR).date()).isEqualTo(FRIDAY);
    server.verify();
  }

  @Test
  void on_whenTheBookIsFromALaterDay_throwsUnavailable() {
    LocalDate thursday = FRIDAY.minusDays(1);
    expect(thursday, EUR, book("EUR"));

    assertUnavailable(() -> provider.on(thursday, EUR));
    server.verify();
  }

  @Test
  void on_rejectsNulls() {
    assertThatThrownBy(() -> provider.on(null, EUR)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> provider.on(FRIDAY, null)).isInstanceOf(NullPointerException.class);
  }

  private void expect(LocalDate date, Currency base, String body) {
    server
        .expect(requestTo(url(date, base)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
  }

  private void notFound(LocalDate date, Currency base) {
    server
        .expect(requestTo(url(date, base)))
        .andRespond(
            withStatus(HttpStatus.NOT_FOUND)
                .body("{\"message\":\"not found\"}")
                .contentType(MediaType.APPLICATION_JSON));
  }

  private static String url(LocalDate date, Currency base) {
    return BASE + "/" + date + "?from=" + base.getCurrencyCode();
  }

  private static String book(String base) {
    return "{\"base\":\"" + base + "\",\"date\":\"2026-12-18\",\"rates\":{\"GBP\":0.8}}";
  }

  private static String bookOn(LocalDate date) {
    return "{\"base\":\"EUR\",\"date\":\"" + date + "\",\"rates\":{\"GBP\":0.8}}";
  }

  private void expect(Currency base, String body) {
    server
        .expect(requestTo(url(base)))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
  }

  private void respond(Currency base, String body) {
    expect(base, body);
  }

  private static void assertUnavailable(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOf(ReferenceRatesUnavailableException.class)
        .hasMessage("Reference rates are unavailable")
        .hasMessageNotContaining("do-not-leak")
        .hasMessageNotContaining("{");
  }

  private static String url(Currency base) {
    return BASE + "/latest?from=" + base.getCurrencyCode();
  }

  private static String usdBook() {
    return "{\"base\":\"USD\",\"date\":\"2026-12-01\",\"rates\":{\"EUR\":0.9168}}";
  }

  private static String fixture(String name) {
    try (InputStream in =
        FrankfurterRateProviderTest.class.getResourceAsStream("/frankfurter/" + name)) {
      if (in == null) {
        throw new IllegalStateException("Missing fixture " + name);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException ex) {
      throw new IllegalStateException("Could not read fixture " + name, ex);
    }
  }

  private static final class AdjustableClock extends Clock {

    private Instant instant;

    private AdjustableClock(Instant instant) {
      this.instant = instant;
    }

    private void advance(Duration duration) {
      instant = instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
