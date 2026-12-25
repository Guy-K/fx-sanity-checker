package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.guyk.fxcheck.config.QuoteCheckConfig;
import io.github.guyk.fxcheck.domain.CurrencyPair;
import io.github.guyk.fxcheck.domain.Quote;
import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import io.github.guyk.fxcheck.domain.QuoteCheckResult;
import io.github.guyk.fxcheck.domain.QuoteChecker;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import io.github.guyk.fxcheck.domain.ReferenceRatesUnavailableException;
import io.github.guyk.fxcheck.domain.UnknownCurrencyException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.LinkedMultiValueMap;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(
    controllers = {RatesController.class, QuotesController.class},
    properties = {
      "spring.mvc.problemdetails.enabled=true",
      "fxcheck.policy.max-spread-bps=20",
      "fxcheck.policy.max-deviation-bps=100",
      "fxcheck.policy.max-quote-age=5m",
      "fxcheck.policy.max-reference-age-days=4"
    })
@Import({QuoteCheckConfig.class, RatesAndQuotesApiTest.FixedClock.class})
class RatesAndQuotesApiTest {

  private static final Instant NOW = Instant.parse("2026-12-02T10:15:30Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final LocalDate REFERENCE_DATE = LocalDate.of(2026, 12, 1);
  private static final Currency EUR = Currency.getInstance("EUR");
  private static final Currency USD = Currency.getInstance("USD");
  private static final Currency GBP = Currency.getInstance("GBP");
  private static final Currency JPY = Currency.getInstance("JPY");
  private static final String DAILY = "/api/v1/rates/daily";
  private static final String QUOTE =
      "{\"pair\":\"EURUSD\",\"bid\":1.0841,\"ask\":1.0843,\"timestamp\":\"2026-12-02T10:15:30Z\"}";

  private static final JsonMapper JSON =
      JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

  private final MockMvc mvc;
  private final ReferenceRateProvider rates;

  @Autowired
  RatesAndQuotesApiTest(MockMvc mvc, @MockitoBean ReferenceRateProvider rates) {
    this.mvc = mvc;
    this.rates = rates;
  }

  @Test
  void latest_returnsTheReferenceBook() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body = ok(get("/api/v1/rates/latest").param("base", "EUR"));

    assertThat(body.path("base").asString()).isEqualTo("EUR");
    assertThat(body.path("date").asString()).isEqualTo("2026-12-01");
    assertThat(body.path("rates").path("USD").decimalValue()).isEqualByComparingTo("1.0842");
    assertThat(body.path("rates").path("GBP").decimalValue()).isEqualByComparingTo("0.8");
    assertThat(body.path("rates").path("JPY").decimalValue()).isEqualByComparingTo("160");
    assertThat(body.path("rates").size()).isEqualTo(3);
    verify(rates).latest(EUR);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void latest_acceptsALowerCaseCode() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body = ok(get("/api/v1/rates/latest").param("base", "eur"));

    assertThat(body.path("base").asString()).isEqualTo("EUR");
    verify(rates).latest(EUR);
  }

  @ParameterizedTest(name = "base {0}")
  @ValueSource(strings = {"USD", "usd"})
  void latest_acceptsUsdInEitherCase(String base) throws Exception {
    ReferenceRates book =
        new ReferenceRates(USD, REFERENCE_DATE, Map.of(EUR, new BigDecimal("0.9178")));
    when(rates.latest(USD)).thenReturn(book);

    JsonNode body = ok(get("/api/v1/rates/latest").param("base", base));

    assertThat(body.path("base").asString()).isEqualTo("USD");
    assertThat(body.path("date").asString()).isEqualTo("2026-12-01");
    assertThat(body.path("rates").path("EUR").decimalValue()).isEqualByComparingTo("0.9178");
    verify(rates).latest(USD);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void latest_ignoresAUrlSuppliedOnTheRequest() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    ok(
        get("/api/v1/rates/latest")
            .param("base", "EUR")
            .param("url", "http://169.254.169.254/latest"));

    verify(rates).latest(EUR);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void daily_whenTheDayHasNoBook_returnsTheLastOneWithBothDates() throws Exception {
    LocalDate sunday = LocalDate.of(2026, 11, 29);
    LocalDate friday = LocalDate.of(2026, 11, 27);
    when(rates.on(sunday, USD))
        .thenReturn(new ReferenceRates(USD, friday, Map.of(EUR, new BigDecimal("0.9178"))));

    JsonNode body = ok(get(DAILY).param("date", "2026-11-29").param("base", "usd"));

    assertThat(body.propertyNames())
        .containsExactlyInAnyOrder("base", "requestedDate", "date", "rates");
    assertThat(body.path("base").asString()).isEqualTo("USD");
    assertThat(body.path("requestedDate").asString()).isEqualTo("2026-11-29");
    assertThat(body.path("date").asString()).isEqualTo("2026-11-27");
    assertThat(body.path("rates").size()).isEqualTo(1);
    assertThat(body.path("rates").path("EUR").decimalValue()).isEqualByComparingTo("0.9178");
    verify(rates).on(sunday, USD);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void daily_ignoresAUrlSuppliedOnTheRequest() throws Exception {
    when(rates.on(REFERENCE_DATE, EUR)).thenReturn(eurBook());

    ok(
        get(DAILY)
            .param("date", "2026-12-01")
            .param("base", "EUR")
            .param("url", "http://169.254.169.254/latest"));

    verify(rates).on(REFERENCE_DATE, EUR);
    verifyNoMoreInteractions(rates);
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"1999-01-04", "2026-12-02"})
  void daily_acceptsTheFirstDayAndToday(String date) throws Exception {
    when(rates.on(LocalDate.parse(date), EUR)).thenReturn(eurBook());

    JsonNode body = ok(get(DAILY).param("date", date).param("base", "EUR"));

    assertThat(body.path("requestedDate").asString()).isEqualTo(date);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidDailyQueries")
  void daily_whenTheQueryIsInvalid_returnsAProblemDetail(
      String name, LinkedMultiValueMap<String, String> params, List<String> expected)
      throws Exception {
    MvcResult result = mvc.perform(get(DAILY).params(params)).andReturn();

    assertProblem(result, 400, "Bad Request", "The request is not valid", DAILY);
    assertThat(errors(json(result))).containsExactlyInAnyOrderElementsOf(expected);
    verifyNoInteractions(rates);
  }

  static Stream<Arguments> invalidDailyQueries() {
    String notADate = "date=must be a date such as 2026-12-18";
    return Stream.of(
        Arguments.of(
            "nothing", params(), List.of("date=must not be blank", "base=must not be blank")),
        daily("blank date", " ", "EUR", "date=must not be blank"),
        daily(
            "the day before the first", "1999-01-03", "EUR", "date=must not be before 1999-01-04"),
        daily("tomorrow", "2026-12-03", "EUR", "date=must not be in the future"),
        daily("not a day", "2026-02-30", "EUR", notADate),
        daily("another format", "18/12/2026", "EUR", notADate),
        daily("a path", "../latest", "EUR", notADate),
        daily("unknown base", "2026-12-01", "XYZ", "base=must be an ISO 4217 currency code"));
  }

  private static Arguments daily(String name, String date, String base, String error) {
    return Arguments.of(name, params("date", date, "base", base), List.of(error));
  }

  @Test
  void daily_whenTheBaseHasNoRates_returnsAProblemDetail() throws Exception {
    when(rates.on(REFERENCE_DATE, JPY))
        .thenThrow(new UnknownCurrencyException("No reference rate for JPY on 2026-12-01"));

    MvcResult result =
        mvc.perform(get(DAILY).param("date", "2026-12-01").param("base", "JPY")).andReturn();

    assertProblem(result, 400, "Bad Request", "No reference rate for JPY on 2026-12-01", DAILY);
  }

  @Test
  void daily_whenTheRatesAreUnavailable_returnsBadGateway() throws Exception {
    when(rates.on(REFERENCE_DATE, EUR))
        .thenThrow(new ReferenceRatesUnavailableException("upstream says no"));

    MvcResult result =
        mvc.perform(get(DAILY).param("date", "2026-12-01").param("base", "EUR")).andReturn();

    assertProblem(result, 502, "Bad Gateway", "Reference rates are unavailable", DAILY);
    assertThat(body(result)).doesNotContain("upstream");
  }

  @Test
  void cross_returnsTheRateThroughEur() throws Exception {
    ReferenceRates book = eurBook();
    when(rates.latest(EUR)).thenReturn(book);

    JsonNode body = ok(get("/api/v1/rates/cross").param("from", "gbp").param("to", "JPY"));

    assertThat(body.path("base").asString()).isEqualTo("EUR");
    assertThat(body.path("from").asString()).isEqualTo("GBP");
    assertThat(body.path("to").asString()).isEqualTo("JPY");
    assertThat(body.path("date").asString()).isEqualTo("2026-12-01");
    assertThat(body.path("rate").decimalValue()).isEqualByComparingTo(book.crossRate(GBP, JPY));
    verify(rates).latest(EUR);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void cross_whenFromIsEur_returnsTheStoredRate() throws Exception {
    ReferenceRates book = eurBook();
    when(rates.latest(EUR)).thenReturn(book);

    JsonNode body = ok(get("/api/v1/rates/cross").param("from", "EUR").param("to", "USD"));

    assertThat(body.path("rate").decimalValue()).isEqualByComparingTo(book.crossRate(EUR, USD));
    verify(rates).latest(EUR);
  }

  @Test
  void check_whenTheQuoteMatchesTheReference_returnsPass() throws Exception {
    ReferenceRates book = eurBook();
    when(rates.latest(EUR)).thenReturn(book);
    QuoteCheckResult expected =
        checker()
            .check(
                new Quote(
                    CurrencyPair.parse("EURUSD"),
                    new BigDecimal("1.0841"),
                    new BigDecimal("1.0843"),
                    NOW),
                book);

    JsonNode body =
        ok(post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content(QUOTE));

    assertThat(body.path("status").asString()).isEqualTo("PASS");
    assertThat(body.path("findings")).isEmpty();
    assertDecimal(body, "mid", expected.mid());
    assertDecimal(body, "referenceRate", expected.referenceRate());
    assertDecimal(body, "spreadBps", expected.spreadBps());
    assertDecimal(body, "deviationBps", expected.deviationBps());
    verify(rates).latest(EUR);
    verifyNoMoreInteractions(rates);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("quoteAges")
  void check_appliesTheQuoteAgeRules(String name, String timestamp, String status, String code)
      throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "1.0841", "1.0843", "\"" + timestamp + "\"")));

    assertThat(body.path("status").asString()).as(name).isEqualTo(status);
    if (code == null) {
      assertThat(body.path("findings")).isEmpty();
    } else {
      assertThat(body.path("findings")).hasSize(1);
      assertThat(body.path("findings").get(0).path("code").asString()).isEqualTo(code);
    }
    verify(rates).latest(EUR);
  }

  static Stream<Arguments> quoteAges() {
    return Stream.of(
        Arguments.of(
            "one nanosecond inside five seconds", "2026-12-02T10:15:34.999999999Z", "PASS", null),
        Arguments.of("five seconds ahead", "2026-12-02T10:15:35Z", "PASS", null),
        Arguments.of(
            "one nanosecond past five seconds",
            "2026-12-02T10:15:35.000000001Z",
            "FAIL",
            "FUTURE_QUOTE"),
        Arguments.of("six seconds ahead", "2026-12-02T10:15:36Z", "FAIL", "FUTURE_QUOTE"),
        Arguments.of(
            "one nanosecond inside five minutes", "2026-12-02T10:10:30.000000001Z", "PASS", null),
        Arguments.of("five minutes old", "2026-12-02T10:10:30Z", "PASS", null),
        Arguments.of(
            "one nanosecond past five minutes",
            "2026-12-02T10:10:29.999999999Z",
            "WARN",
            "STALE_QUOTE"),
        Arguments.of("six minutes old", "2026-12-02T10:09:30Z", "WARN", "STALE_QUOTE"));
  }

  @Test
  void check_acceptsASlashedLowerCasePair() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"eur/usd\"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("PASS");
    verify(rates).latest(EUR);
  }

  @Test
  void check_pricesACrossPairThroughTheEurBook() throws Exception {
    ReferenceRates book = eurBook();
    when(rates.latest(EUR)).thenReturn(book);

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"GBPJPY\"", "199.9", "200.1", "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("PASS");
    assertDecimal(body, "referenceRate", book.crossRate(GBP, JPY));
    verify(rates).latest(EUR);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void check_whenBidIsZero_returnsFailRatherThanAClientError() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "0", "1.0843", "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("FAIL");
    assertThat(body.path("findings").size()).isEqualTo(1);
    assertThat(body.path("findings").get(0).path("code").asString())
        .isEqualTo("NON_POSITIVE_PRICE");
    assertThat(body.path("findings").get(0).path("severity").asString()).isEqualTo("FAIL");
    assertThat(body.path("mid").isNull()).isTrue();
    assertThat(body.path("referenceRate").isNull()).isTrue();
    assertThat(body.path("spreadBps").isNull()).isTrue();
    assertThat(body.path("deviationBps").isNull()).isTrue();
  }

  @Test
  void check_whenBidIsZeroWithAScale_returnsFailRatherThanAClientError() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "0.00", "1.0843", "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("FAIL");
    assertThat(body.path("findings").get(0).path("code").asString())
        .isEqualTo("NON_POSITIVE_PRICE");
  }

  @Test
  void check_whenBidIsNegative_returnsFailRatherThanAClientError() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "-1.5", "1.0843", "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("FAIL");
    assertThat(body.path("findings").get(0).path("code").asString())
        .isEqualTo("NON_POSITIVE_PRICE");
  }

  @Test
  void check_acceptsAPriceAtTheScaleLimit() throws Exception {
    ReferenceRates book = eurBook();
    when(rates.latest(EUR)).thenReturn(book);
    String bid = "1.0841" + "0".repeat(BoundedScale.MAX_SCALE - 4);
    String ask = "1.0843" + "0".repeat(BoundedScale.MAX_SCALE - 4);
    QuoteCheckResult expected =
        checker()
            .check(
                new Quote(
                    CurrencyPair.parse("EURUSD"), new BigDecimal(bid), new BigDecimal(ask), NOW),
                book);

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", bid, ask, "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("PASS");
    assertDecimal(body, "mid", expected.mid());
    verify(rates).latest(EUR);
  }

  @Test
  void check_acceptsANegativeScaleAtTheLimitAndStillRunsTheCheck() throws Exception {
    ReferenceRates book = eurBook();
    when(rates.latest(EUR)).thenReturn(book);

    JsonNode body =
        ok(
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "1.0841", "1e16", "\"2026-12-02T10:15:30Z\"")));

    assertThat(body.path("status").asString()).isEqualTo("FAIL");
    assertDecimal(body, "referenceRate", book.crossRate(EUR, USD));
    verify(rates).latest(EUR);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidLatest")
  void latest_whenTheQueryIsInvalid_returnsAProblemDetail(
      String name, LinkedMultiValueMap<String, String> params, String field, String message)
      throws Exception {
    MvcResult result = mvc.perform(get("/api/v1/rates/latest").params(params)).andReturn();

    assertProblem(result, 400, "Bad Request", "The request is not valid", "/api/v1/rates/latest");
    assertThat(errors(json(result))).containsExactly(field + "=" + message);
    verifyNoInteractions(rates);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidCross")
  void cross_whenTheQueryIsInvalid_returnsAProblemDetail(
      String name, LinkedMultiValueMap<String, String> params, String field, String message)
      throws Exception {
    MvcResult result = mvc.perform(get("/api/v1/rates/cross").params(params)).andReturn();

    assertProblem(result, 400, "Bad Request", "The request is not valid", "/api/v1/rates/cross");
    assertThat(errors(json(result))).containsExactly(field + "=" + message);
    verifyNoInteractions(rates);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidQuotes")
  void check_whenTheBodyIsInvalid_returnsAProblemDetail(
      String name, String body, List<String> expectedErrors) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn();

    assertProblem(result, 400, "Bad Request", "The request is not valid", "/api/v1/quotes/check");
    assertThat(errors(json(result))).containsExactlyInAnyOrderElementsOf(expectedErrors);
    verifyNoInteractions(rates);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unreadableQuotes")
  void check_whenTheBodyCannotBeRead_returnsAProblemDetailWithoutInternalDetail(
      String name, MockHttpServletRequestBuilder request) throws Exception {
    MvcResult result = mvc.perform(request).andReturn();

    assertProblem(
        result, 400, "Bad Request", "The request body could not be read", "/api/v1/quotes/check");
    assertThat(json(result).has("errors")).isFalse();
    verifyNoInteractions(rates);
  }

  @Test
  void check_whenTheCurrencyIsMissingFromTheBook_returnsAProblemDetail() throws Exception {
    when(rates.latest(EUR))
        .thenReturn(new ReferenceRates(EUR, REFERENCE_DATE, Map.of(GBP, new BigDecimal("0.8"))));

    MvcResult result =
        mvc.perform(
                post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content(QUOTE))
            .andReturn();

    assertProblem(result, 400, "Bad Request", "No reference rate for USD", "/api/v1/quotes/check");
    assertThat(json(result).has("errors")).isFalse();
  }

  @Test
  void cross_whenTheCurrencyIsMissingFromTheBook_returnsAProblemDetail() throws Exception {
    when(rates.latest(EUR)).thenReturn(eurBook());

    MvcResult result =
        mvc.perform(get("/api/v1/rates/cross").param("from", "CHF").param("to", "USD")).andReturn();

    assertProblem(result, 400, "Bad Request", "No reference rate for CHF", "/api/v1/rates/cross");
    assertThat(json(result).has("errors")).isFalse();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unavailable")
  void whenRatesAreUnavailable_returnsBadGatewayWithoutInternalDetail(
      String name, MockHttpServletRequestBuilder request) throws Exception {
    when(rates.latest(any()))
        .thenThrow(
            new ReferenceRatesUnavailableException(
                "LEAKED_UPSTREAM_BODY",
                new IllegalStateException(
                    "org.springframework.web.client.RestClientException at"
                        + " io.github.guyk.fxcheck.rates.FrankfurterRateProvider tools.jackson")));

    MvcResult result = mvc.perform(request).andReturn();

    assertProblem(
        result,
        502,
        "Bad Gateway",
        "Reference rates are unavailable",
        result.getRequest().getRequestURI());
    assertThat(json(result).has("errors")).isFalse();
    assertThat(body(result)).doesNotContain("LEAKED_UPSTREAM_BODY");
  }

  @Test
  void cross_whenTheReferenceRateRoundsToZero_returnsBadGatewayWithoutTheMaths() throws Exception {
    when(rates.latest(EUR))
        .thenReturn(
            new ReferenceRates(EUR, REFERENCE_DATE, Map.of(USD, new BigDecimal("0.0000004"))));

    MvcResult result =
        mvc.perform(get("/api/v1/rates/cross").param("from", "EUR").param("to", "USD")).andReturn();

    assertProblem(
        result, 502, "Bad Gateway", "Reference rates are unavailable", "/api/v1/rates/cross");
    assertThat(body(result)).doesNotContain("rounds to zero");
  }

  @Test
  void whenTheCheckFailsUnexpectedly_returnsAProblemDetailWithoutInternalDetail() throws Exception {
    when(rates.latest(any()))
        .thenThrow(
            new IllegalStateException(
                "LEAKED_UPSTREAM_BODY org.springframework io.github.guyk.fxcheck"));

    MvcResult result = mvc.perform(get("/api/v1/rates/latest").param("base", "EUR")).andReturn();

    assertProblem(
        result,
        500,
        "Internal Server Error",
        "The request could not be completed",
        "/api/v1/rates/latest");
    assertThat(body(result)).doesNotContain("LEAKED_UPSTREAM_BODY");
  }

  @Test
  void validationStillReturnsJsonWhenTheClientAsksForJson() throws Exception {
    MvcResult result =
        mvc.perform(
                get("/api/v1/rates/latest").param("base", "QQQ").accept(MediaType.APPLICATION_JSON))
            .andReturn();

    assertProblem(result, 400, "Bad Request", "The request is not valid", "/api/v1/rates/latest");
  }

  @Test
  void unknownPath_returnsAProblemDetail() throws Exception {
    MvcResult result = mvc.perform(get("/api/v1/missing")).andReturn();

    assertProblem(result, 404, "Not Found", "No endpoint matches this request", "/api/v1/missing");
    verifyNoInteractions(rates);
  }

  @Test
  void unsupportedMediaType_returnsAProblemDetailWithoutTheConverter() throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/v1/quotes/check").contentType(MediaType.TEXT_PLAIN).content("not json"))
            .andReturn();

    assertProblem(
        result,
        415,
        "Unsupported Media Type",
        "The request could not be completed",
        "/api/v1/quotes/check");
    assertThat(result.getResponse().getHeader(HttpHeaders.ACCEPT)).contains("application/json");
    verifyNoInteractions(rates);
  }

  @Test
  void unsupportedMethod_returnsAProblemDetail() throws Exception {
    MvcResult result = mvc.perform(post("/api/v1/rates/latest")).andReturn();

    assertProblem(
        result,
        405,
        "Method Not Allowed",
        "The HTTP method is not supported",
        "/api/v1/rates/latest");
    assertThat(result.getResponse().getHeader(HttpHeaders.ALLOW)).contains("GET");
    verifyNoInteractions(rates);
  }

  static Stream<Arguments> invalidLatest() {
    return Stream.of(
        Arguments.of("missing base", params(), "base", "must not be blank"),
        Arguments.of("blank base", params("base", " "), "base", "must not be blank"),
        Arguments.of(
            "unknown base", params("base", "QQQ"), "base", "must be an ISO 4217 currency code"),
        Arguments.of(
            "base is not a code",
            params("base", "EURO"),
            "base",
            "must be an ISO 4217 currency code"));
  }

  static Stream<Arguments> invalidCross() {
    return Stream.of(
        Arguments.of("missing from", params("to", "JPY"), "from", "must not be blank"),
        Arguments.of("missing to", params("from", "GBP"), "to", "must not be blank"),
        Arguments.of("blank from", params("from", "", "to", "JPY"), "from", "must not be blank"),
        Arguments.of("blank to", params("from", "GBP", "to", " "), "to", "must not be blank"),
        Arguments.of(
            "unknown from",
            params("from", "QQQ", "to", "JPY"),
            "from",
            "must be an ISO 4217 currency code"),
        Arguments.of(
            "unknown to",
            params("from", "GBP", "to", "QQQ"),
            "to",
            "must be an ISO 4217 currency code"),
        Arguments.of(
            "same currency", params("from", "GBP", "to", "gbp"), "to", "Currencies must differ"));
  }

  static Stream<Arguments> invalidQuotes() {
    return Stream.of(
        Arguments.of(
            "empty object",
            "{}",
            List.of(
                "pair=must not be blank",
                "bid=must not be null",
                "ask=must not be null",
                "timestamp=must not be null")),
        Arguments.of(
            "blank pair",
            quote("\" \"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("pair=must not be blank")),
        Arguments.of(
            "malformed pair",
            quote("\"EUR\"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("pair=Currency pair must look like EURUSD or EUR/USD")),
        Arguments.of(
            "pair with a trailing space",
            quote("\"EURUSD \"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("pair=Currency pair must look like EURUSD or EUR/USD")),
        Arguments.of(
            "pair that names a class",
            quote("\"org.springframework.Evil\"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("pair=Currency pair must look like EURUSD or EUR/USD")),
        Arguments.of(
            "unknown currency",
            quote("\"QQQUSD\"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("pair=Unknown currency: QQQ")),
        Arguments.of(
            "same currency",
            quote("\"EUR/EUR\"", "1.0841", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("pair=Currencies in a pair must differ")),
        Arguments.of(
            "missing bid",
            "{\"pair\":\"EURUSD\",\"ask\":1.0843,\"timestamp\":\"2026-12-02T10:15:30Z\"}",
            List.of("bid=must not be null")),
        Arguments.of(
            "missing ask",
            "{\"pair\":\"EURUSD\",\"bid\":1.0841,\"timestamp\":\"2026-12-02T10:15:30Z\"}",
            List.of("ask=must not be null")),
        Arguments.of(
            "missing timestamp",
            "{\"pair\":\"EURUSD\",\"bid\":1.0841,\"ask\":1.0843}",
            List.of("timestamp=must not be null")),
        Arguments.of(
            "bid scale just past the limit",
            quote("\"EURUSD\"", "1e-17", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("bid=" + scaleMessage())),
        Arguments.of(
            "ask scale just past the limit on the other side",
            quote("\"EURUSD\"", "1.0841", "1e17", "\"2026-12-02T10:15:30Z\""),
            List.of("ask=" + scaleMessage())),
        Arguments.of(
            "bid scale large enough to blow up arithmetic",
            quote("\"EURUSD\"", "1e-1000000000", "1.0843", "\"2026-12-02T10:15:30Z\""),
            List.of("bid=" + scaleMessage())),
        Arguments.of(
            "ask scale large enough to blow up arithmetic",
            quote("\"EURUSD\"", "1.0841", "1e1000000000", "\"2026-12-02T10:15:30Z\""),
            List.of("ask=" + scaleMessage())));
  }

  private static String scaleMessage() {
    return "scale must be between -" + BoundedScale.MAX_SCALE + " and " + BoundedScale.MAX_SCALE;
  }

  static Stream<Arguments> unreadableQuotes() {
    return Stream.of(
        Arguments.of(
            "missing body", post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON)),
        Arguments.of(
            "truncated json",
            post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content("{")),
        Arguments.of(
            "bid is not a number",
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "\"nope\"", "1.0843", "\"2026-12-02T10:15:30Z\""))),
        Arguments.of(
            "timestamp is not a time",
            post("/api/v1/quotes/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content(quote("\"EURUSD\"", "1.0841", "1.0843", "\"yesterday\""))));
  }

  static Stream<Arguments> unavailable() {
    return Stream.of(
        Arguments.of("latest", get("/api/v1/rates/latest").param("base", "EUR")),
        Arguments.of("cross", get("/api/v1/rates/cross").param("from", "GBP").param("to", "JPY")),
        Arguments.of(
            "check",
            post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content(QUOTE)));
  }

  private JsonNode ok(MockHttpServletRequestBuilder request) throws Exception {
    MvcResult result = mvc.perform(request).andReturn();
    String response = body(result);
    assertThat(result.getResponse().getStatus()).as(response).isEqualTo(200);
    assertThat(result.getResponse().getContentType()).as(response).contains("application/json");
    return JSON.readTree(response);
  }

  private static void assertProblem(
      MvcResult result, int status, String title, String detail, String instance) throws Exception {
    String response = body(result);
    assertThat(result.getResponse().getStatus()).as(response).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .as(response)
        .contains("application/problem+json");
    JsonNode node = JSON.readTree(response);
    assertThat(node.path("type").asString()).isEqualTo("about:blank");
    assertThat(node.path("title").asString()).isEqualTo(title);
    assertThat(node.path("status").intValue()).isEqualTo(status);
    assertThat(node.path("detail").asString()).isEqualTo(detail);
    assertThat(node.path("instance").asString()).isEqualTo(instance);
    assertNoInternalDetail(response);
  }

  private static void assertNoInternalDetail(String response) {
    assertThat(response)
        .doesNotContain("Exception")
        .doesNotContain("Caused by")
        .doesNotContain("\tat ")
        .doesNotContain("io.github.guyk")
        .doesNotContain("org.springframework")
        .doesNotContain("tools.jackson")
        .doesNotContain("com.fasterxml")
        .doesNotContain("java.lang")
        .doesNotContain("Frankfurter");
  }

  private static List<String> errors(JsonNode node) {
    List<String> found = new ArrayList<>();
    for (JsonNode error : node.path("errors")) {
      found.add(error.path("field").asString() + "=" + error.path("message").asString());
    }
    return found;
  }

  private static JsonNode json(MvcResult result) throws Exception {
    return JSON.readTree(body(result));
  }

  private static String body(MvcResult result) throws Exception {
    return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
  }

  private static void assertDecimal(JsonNode body, String field, BigDecimal expected) {
    assertThat(body.path(field).decimalValue()).isEqualByComparingTo(expected);
  }

  private static QuoteChecker checker() {
    return new QuoteChecker(CLOCK, QuoteCheckPolicy.defaults());
  }

  private static ReferenceRates eurBook() {
    return new ReferenceRates(
        EUR,
        REFERENCE_DATE,
        Map.of(
            USD, new BigDecimal("1.0842"),
            GBP, new BigDecimal("0.8"),
            JPY, new BigDecimal("160")));
  }

  private static String quote(String pair, String bid, String ask, String timestamp) {
    return "{\"pair\":"
        + pair
        + ",\"bid\":"
        + bid
        + ",\"ask\":"
        + ask
        + ",\"timestamp\":"
        + timestamp
        + "}";
  }

  private static LinkedMultiValueMap<String, String> params(String... pairs) {
    LinkedMultiValueMap<String, String> params = new LinkedMultiValueMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      params.add(pairs[i], pairs[i + 1]);
    }
    return params;
  }

  @TestConfiguration
  static class FixedClock {
    @Bean
    Clock clock() {
      return CLOCK;
    }
  }
}
