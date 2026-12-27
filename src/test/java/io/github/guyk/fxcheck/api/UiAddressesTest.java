package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.guyk.fxcheck.config.UiConfig;
import io.github.guyk.fxcheck.domain.QuoteChecker;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Which addresses get the UI, and which keep the API's JSON. */
@WebMvcTest(RatesController.class)
@Import(UiConfig.class)
class UiAddressesTest {

  /** What a browser sends when a user opens an address. */
  private static final String BROWSER =
      "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

  private final MockMvc mvc;

  @MockitoBean private ReferenceRateProvider rates;
  @MockitoBean private QuoteChecker checker;

  @Autowired
  UiAddressesTest(MockMvc mvc) {
    this.mvc = mvc;
  }

  @Test
  void theAddressOfAPageOpensTheUi() throws Exception {
    mvc.perform(get("/rates").param("date", "2026-12-18").header("Accept", BROWSER))
        .andExpect(status().isOk())
        .andExpect(forwardedUrl("/index.html"));
  }

  @Test
  void aSlashAtTheEndGoesToThePageAndKeepsTheChosenDay() throws Exception {
    mvc.perform(get("/rates/?date=2026-12-18&base=GBP").header("Accept", BROWSER))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/rates?date=2026-12-18&base=GBP"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/other", "/rate", "/rates/other", "/apis"})
  void aBrowserGetsTheUiForAnUnknownAddressAndStillA404(String address) throws Exception {
    mvc.perform(get(address).header("Accept", BROWSER))
        .andExpect(status().isNotFound())
        .andExpect(forwardedUrl("/index.html"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/api", "/api/v1/missing", "/actuator", "/actuator/info"})
  void anUnknownServiceAddressStaysAProblemDetailInABrowser(String address) throws Exception {
    mvc.perform(get(address).header("Accept", BROWSER))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.detail").value("No endpoint matches this request"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"*/*", "application/json", "image/avif,image/webp,*/*;q=0.8"})
  void aCallerThatDoesNotAskForAPageGetsAProblemDetail(String accept) throws Exception {
    mvc.perform(get("/other").header("Accept", accept))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void aCallerWithoutAnAcceptHeaderGetsAProblemDetail() throws Exception {
    mvc.perform(get("/other"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void aFormPostedToAnUnknownAddressDoesNotOpenTheUi() throws Exception {
    mvc.perform(post("/other").header("Accept", BROWSER))
        .andExpect(status().is4xxClientError())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  /** Tested alone, because the page is there or not depending on whether the UI was built. */
  @Test
  void aMissingUiIsNotLookedForAgain() {
    List<HandlerExceptionResolver> resolvers = new ArrayList<>();
    new UiConfig().extendHandlerExceptionResolvers(resolvers);
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/index.html");
    request.addHeader("Accept", BROWSER);
    Exception missing = new NoResourceFoundException(HttpMethod.GET, "/index.html", "index.html");

    assertThat(resolvers)
        .singleElement()
        .extracting(resolver ->
            resolver.resolveException(request, new MockHttpServletResponse(), null, missing))
        .isNull();
  }
}
