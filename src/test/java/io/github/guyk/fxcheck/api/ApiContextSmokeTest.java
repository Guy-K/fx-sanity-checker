package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.guyk.fxcheck.config.QuoteCheckPolicyProperties;
import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import io.github.guyk.fxcheck.domain.QuoteChecker;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.rates.FrankfurterRateProvider;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ApiContextSmokeTest {

  private final ReferenceRateProvider rates;
  private final QuoteChecker checker;
  private final QuoteCheckPolicyProperties policy;
  private final MockMvc mvc;

  @Autowired
  ApiContextSmokeTest(
      @MockitoBean ReferenceRateProvider rates,
      QuoteChecker checker,
      QuoteCheckPolicyProperties policy,
      MockMvc mvc) {
    this.rates = rates;
    this.checker = checker;
    this.policy = policy;
    this.mvc = mvc;
  }

  @Test
  void contextStartsWithTheProviderMocked() throws Exception {
    assertThat(mockingDetails(rates).isMock()).isTrue();
    assertThat(rates).isNotInstanceOf(FrankfurterRateProvider.class);
    assertThat(checker).isNotNull();
    assertThat(policy.maxSpreadBps()).isEqualTo(20);
    assertThat(policy.maxDeviationBps()).isEqualTo(100);
    assertThat(policy.maxQuoteAge()).isEqualTo(Duration.ofMinutes(5));
    assertThat(policy.maxReferenceAgeDays()).isEqualTo(4);
    assertThat(policy.toPolicy()).isEqualTo(QuoteCheckPolicy.defaults());

    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(content().string(not(containsString("diskSpace"))));
    mvc.perform(get("/actuator/info")).andExpect(status().isNotFound());
    mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
    mvc.perform(get("/actuator/health/liveness")).andExpect(status().isNotFound());
  }

  @Test
  void theAddressOfAUiPageOpensTheUi() throws Exception {
    mvc.perform(get("/rates").param("date", "2026-12-18"))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/index.html"));
    mvc.perform(get("/other")).andExpect(status().isNotFound());
  }
}
