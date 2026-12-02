package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.guyk.fxcheck.domain.InvalidCurrencyPairException;
import io.github.guyk.fxcheck.domain.UnknownCurrencyException;
import java.net.URI;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;

class ApiExceptionHandlerTest {

  private final ApiExceptionHandler handler = new ApiExceptionHandler();
  private final MockHttpServletRequest request =
      new MockHttpServletRequest("POST", "/api/v1/quotes/check");

  @Test
  void invalidPairUsesTheDomainMessage() {
    ProblemDetail detail =
        (ProblemDetail)
            handler
                .domainFailure(
                    new InvalidCurrencyPairException("Currencies in a pair must differ"), request)
                .getBody();

    assertThat(detail.getStatus()).isEqualTo(400);
    assertThat(detail.getTitle()).isEqualTo("Bad Request");
    assertThat(detail.getDetail()).isEqualTo("Currencies in a pair must differ");
    assertThat(detail.getType()).isEqualTo(URI.create("about:blank"));
    assertThat(detail.getInstance()).isEqualTo(URI.create("/api/v1/quotes/check"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("messagesThatMustNotBeCopied")
  void aDomainMessageThatCouldLeakBecomesAGenericDetail(String name, String message) {
    ProblemDetail detail =
        (ProblemDetail)
            handler.domainFailure(new UnknownCurrencyException(message), request).getBody();

    assertThat(detail.getDetail()).as(name).isEqualTo("The request is not valid");
  }

  static Stream<Arguments> messagesThatMustNotBeCopied() {
    return Stream.of(
        Arguments.of("blank", "  "),
        Arguments.of("line break", "No reference rate\nfor USD"),
        Arguments.of("exception word", "Boom Exception"),
        Arguments.of("null", null),
        Arguments.of("carriage return", "bad\rrate"),
        Arguments.of("jdk type", "java.util.Currency"),
        Arguments.of("package name", "org.example.Secret"));
  }
}
