package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.guyk.fxcheck.config.QuoteCheckConfig;
import io.github.guyk.fxcheck.domain.Finding;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import io.github.guyk.fxcheck.domain.ReferenceRatesUnavailableException;
import io.github.guyk.fxcheck.domain.Status;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.slf4j.event.KeyValuePair;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The batch endpoint, a pair policy bound from configuration, and the log of each result. */
@WebMvcTest(
    controllers = QuotesController.class,
    properties = {
      "spring.mvc.problemdetails.enabled=true",
      "fxcheck.policy.max-spread-bps=20",
      "fxcheck.policy.pairs.GBPUSD.max-spread-bps=200"
    })
@Import({QuoteCheckConfig.class, BatchQuotesApiTest.FixedClock.class})
class BatchQuotesApiTest {

  private static final Instant NOW = Instant.parse("2026-12-02T10:15:30Z");
  private static final Currency EUR = Currency.getInstance("EUR");
  private static final String GOOD = quote("EURUSD", "1.0999", "1.1001");
  private static final String WIDE = quote("EURUSD", "1.0950", "1.1050");
  private static final String WIDE_GBP = quote("GBPUSD", "1.3700", "1.3800");
  private static final String ZERO_BID = quote("eur/usd", "0", "1.1");

  private final MockMvc mvc;
  private final ReferenceRateProvider rates;
  private final Logger logger = (Logger) LoggerFactory.getLogger(QuotesController.class);
  private final ListAppender<ILoggingEvent> logged = new ListAppender<>();

  @Autowired
  BatchQuotesApiTest(MockMvc mvc, @MockitoBean ReferenceRateProvider rates) {
    this.mvc = mvc;
    this.rates = rates;
  }

  @BeforeEach
  void setUp() {
    logged.start();
    logger.addAppender(logged);
    when(rates.latest(EUR))
        .thenReturn(
            new ReferenceRates(
                EUR,
                LocalDate.of(2026, 12, 1),
                Map.of(
                    Currency.getInstance("USD"), new BigDecimal("1.1"),
                    Currency.getInstance("GBP"), new BigDecimal("0.8"))));
  }

  @AfterEach
  void tearDown() {
    logger.detachAppender(logged);
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource({"EURUSD, EURUSD, 20", "gbp/usd, GBPUSD, 200", "USDGBP, USDGBP, 20"})
  void limits_areThoseOfThePair(String asked, String pair, int maxSpreadBps) throws Exception {
    mvc.perform(get("/api/v1/quotes/limits").param("pair", asked))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(5))
        .andExpect(jsonPath("$.pair").value(pair))
        .andExpect(jsonPath("$.maxSpreadBps").value(maxSpreadBps))
        .andExpect(jsonPath("$.maxDeviationBps").value(100))
        .andExpect(jsonPath("$.maxQuoteAgeSeconds").value(300))
        .andExpect(jsonPath("$.maxReferenceAgeDays").value(4));
    verifyNoInteractions(rates);
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource({
    "EURXYZ, Unknown currency: XYZ",
    "EUREUR, Currencies in a pair must differ",
    "EUR, Currency pair must look like EURUSD or EUR/USD",
    "' ', must not be blank"
  })
  void limits_whenThePairIsInvalid_saysWhy(String pair, String message) throws Exception {
    mvc.perform(get("/api/v1/quotes/limits").param("pair", pair))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value("pair"))
        .andExpect(jsonPath("$.errors[0].message").value(message));
  }

  @Test
  void checkBatch_returnsOneResultPerQuoteInOrderFromOneBook() throws Exception {
    batch(GOOD, WIDE, ZERO_BID, GOOD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.results.length()").value(4))
        .andExpect(jsonPath("$.results[0].status").value("PASS"))
        .andExpect(jsonPath("$.results[1].status").value("WARN"))
        .andExpect(jsonPath("$.results[1].findings[0].code").value("SPREAD_TOO_WIDE"))
        .andExpect(jsonPath("$.results[2].status").value("FAIL"))
        .andExpect(jsonPath("$.results[2].mid").value(nullValue()))
        .andExpect(jsonPath("$.results[3].status").value("PASS"));

    verify(rates).latest(EUR);
    verifyNoMoreInteractions(rates);
  }

  @Test
  void checkBatch_usesTheConfiguredPairLimitOnlyForThatPair() throws Exception {
    batch(WIDE_GBP, WIDE)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.results[0].status").value("PASS"))
        .andExpect(jsonPath("$.results[0].findings.length()").value(0))
        .andExpect(jsonPath("$.results[1].status").value("WARN"))
        .andExpect(jsonPath("$.results[1].findings.length()").value(1))
        .andExpect(jsonPath("$.results[1].findings[0].code").value("SPREAD_TOO_WIDE"));
  }

  @Test
  void checkBatch_acceptsOneHundredQuotes() throws Exception {
    batch(copies(100, GOOD))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.results.length()").value(100));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidBatches")
  void checkBatch_whenTheBodyIsInvalid_returnsAProblemDetail(
      String name, String body, String field, String message) throws Exception {
    send(body)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.detail").value("The request is not valid"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value(field))
        .andExpect(jsonPath("$.errors[0].message").value(message));

    verifyNoInteractions(rates);
    assertThat(logged.list).isEmpty();
  }

  static Stream<Arguments> invalidBatches() {
    String size = "must hold between 1 and 100 quotes";
    return Stream.of(
        Arguments.of("no quotes field", "{}", "quotes", size),
        Arguments.of("null quotes", "{\"quotes\":null}", "quotes", size),
        Arguments.of("empty list", body(), "quotes", size),
        Arguments.of("101 quotes", body(copies(101, GOOD)), "quotes", size),
        Arguments.of("null entry", body(GOOD, "null"), "quotes[1]", "must not be null"),
        Arguments.of(
            "one bad pair",
            body(GOOD, quote("EURQQQ", "1", "2")),
            "quotes[1].pair",
            "Unknown currency: QQQ"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{", "[]", "{\"quotes\":\"EURUSD\"}", "{\"quotes\":[1]}"})
  void checkBatch_whenTheBodyCannotBeRead_returnsAProblemDetail(String body) throws Exception {
    send(body)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.detail").value("The request body could not be read"))
        .andExpect(jsonPath("$.errors").doesNotExist());

    verifyNoInteractions(rates);
  }

  @Test
  void checkBatch_whenTheListIsFarTooLong_reportsAtMostOneEntryPastTheLimit() throws Exception {
    send(body(copies(1_000, "null")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.length()").value(102));
  }

  @Test
  void checkBatch_whenOnePairIsMissingFromTheBook_rejectsTheBatchAndLogsNothing() throws Exception {
    batch(GOOD, quote("EURAED", "4.0", "4.1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("No reference rate for AED"));

    assertThat(logged.list).isEmpty();
  }

  @Test
  void checkBatch_whenRatesAreUnavailable_returnsBadGateway() throws Exception {
    when(rates.latest(any())).thenThrow(new ReferenceRatesUnavailableException("LEAKED"));

    batch(GOOD)
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.detail").value("Reference rates are unavailable"));
  }

  @Test
  void everyCheckLogsItsResultWithoutTheRequestBody() throws Exception {
    batch(WIDE, ZERO_BID).andExpect(status().isOk());
    mvc.perform(post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content(GOOD))
        .andExpect(status().isOk());

    assertThat(logged.list)
        .allSatisfy(event -> {
          assertThat(event.getLevel()).isEqualTo(Level.INFO);
          assertThat(event.getFormattedMessage())
              .startsWith("Quote checked: pair=EURUSD status=")
              .doesNotContain("1.0950", "1.1050", "1.0999", "1.1001", NOW.toString());
          assertThat(fields(event))
              .containsOnlyKeys("pair", "status", "findings", "spreadBps", "deviationBps")
              .containsEntry("pair", "EURUSD");
        });
    assertThat(logged.list)
        .extracting(event -> fields(event).get("status"))
        .containsExactly(Status.WARN, Status.FAIL, Status.PASS);
    assertThat(logged.list)
        .extracting(event -> fields(event).get("findings"))
        .containsExactly(
            List.of(Finding.Code.SPREAD_TOO_WIDE),
            List.of(Finding.Code.NON_POSITIVE_PRICE),
            List.of());
    assertThat(logged.list.get(0).getFormattedMessage())
        .contains("status=WARN findings=[SPREAD_TOO_WIDE] spreadBps=90.9")
        .contains("deviationBps=0");
    assertThat(logged.list.get(1).getFormattedMessage())
        .endsWith("status=FAIL findings=[NON_POSITIVE_PRICE] spreadBps=null deviationBps=null");
    assertThat((BigDecimal) fields(logged.list.get(0)).get("spreadBps"))
        .isEqualByComparingTo("90.90909090909091");
    assertThat(fields(logged.list.get(1)).get("spreadBps")).isNull();
  }

  private static Map<String, Object> fields(ILoggingEvent event) {
    Map<String, Object> fields = new HashMap<>();
    for (KeyValuePair pair : event.getKeyValuePairs()) {
      fields.put(pair.key, pair.value);
    }
    return fields;
  }

  private ResultActions batch(String... quotes) throws Exception {
    return send(body(quotes));
  }

  private ResultActions send(String body) throws Exception {
    return mvc.perform(
        post("/api/v1/quotes/check-batch").contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private static String[] copies(int count, String quote) {
    return Collections.nCopies(count, quote).toArray(String[]::new);
  }

  private static String body(String... quotes) {
    return "{\"quotes\":[" + String.join(",", quotes) + "]}";
  }

  private static String quote(String pair, String bid, String ask) {
    return "{\"pair\":\"%s\",\"bid\":%s,\"ask\":%s,\"timestamp\":\"%s\"}"
        .formatted(pair, bid, ask, NOW);
  }

  @TestConfiguration
  static class FixedClock {
    @Bean
    Clock clock() {
      return Clock.fixed(NOW, ZoneOffset.UTC);
    }
  }
}
