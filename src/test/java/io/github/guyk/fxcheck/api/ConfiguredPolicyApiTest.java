package io.github.guyk.fxcheck.api;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.guyk.fxcheck.config.QuoteCheckConfig;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.domain.ReferenceRates;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The slice in {@link RatesAndQuotesApiTest} uses the default 20 bps spread. This one sets the
 * limit to zero so a normal EURUSD quote, which passes at 20, has to warn.
 */
@WebMvcTest(
    controllers = QuotesController.class,
    properties = {
      "spring.mvc.problemdetails.enabled=true",
      "fxcheck.policy.max-spread-bps=0",
      "fxcheck.policy.max-deviation-bps=100",
      "fxcheck.policy.max-quote-age=5m",
      "fxcheck.policy.max-reference-age-days=4"
    })
@Import({QuoteCheckConfig.class, ConfiguredPolicyApiTest.FixedClock.class})
class ConfiguredPolicyApiTest {

  private static final Instant NOW = Instant.parse("2026-12-02T10:15:30Z");
  private static final Currency EUR = Currency.getInstance("EUR");
  private static final Currency USD = Currency.getInstance("USD");
  private static final String QUOTE =
      "{\"pair\":\"EURUSD\",\"bid\":1.0841,\"ask\":1.0843,\"timestamp\":\"2026-12-02T10:15:30Z\"}";

  private final MockMvc mvc;
  private final ReferenceRateProvider rates;

  @Autowired
  ConfiguredPolicyApiTest(MockMvc mvc, @MockitoBean ReferenceRateProvider rates) {
    this.mvc = mvc;
    this.rates = rates;
  }

  @Test
  void aPositiveSpreadWarnsWhenTheLimitIsZero() throws Exception {
    when(rates.latest(EUR))
        .thenReturn(
            new ReferenceRates(
                EUR, LocalDate.of(2026, 12, 1), Map.of(USD, new BigDecimal("1.0842"))));

    mvc.perform(post("/api/v1/quotes/check").contentType(MediaType.APPLICATION_JSON).content(QUOTE))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WARN"))
        .andExpect(jsonPath("$.findings.length()").value(1))
        .andExpect(jsonPath("$.findings[0].code").value("SPREAD_TOO_WIDE"))
        .andExpect(jsonPath("$.findings[0].severity").value("WARN"));

    verify(rates).latest(EUR);
  }

  @TestConfiguration
  static class FixedClock {
    @Bean
    Clock clock() {
      return Clock.fixed(NOW, ZoneOffset.UTC);
    }
  }
}
