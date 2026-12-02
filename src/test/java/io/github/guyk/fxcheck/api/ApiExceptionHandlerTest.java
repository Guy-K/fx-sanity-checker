package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.guyk.fxcheck.domain.InvalidCurrencyPairException;
import io.github.guyk.fxcheck.domain.UnknownCurrencyException;
import java.net.URI;
import org.junit.jupiter.api.Test;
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

  @Test
  void aBlankDomainMessageBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler.domainFailure(new UnknownCurrencyException("  "), request).getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
  }

  @Test
  void aDomainMessageWithALineBreakBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler
                .domainFailure(new UnknownCurrencyException("No reference rate\nfor USD"), request)
                .getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
  }

  @Test
  void aDomainMessageThatNamesATypeBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler
                .domainFailure(new UnknownCurrencyException("Boom Exception"), request)
                .getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
    assertThat(detail.getDetail()).doesNotContain("Exception");
  }

  @Test
  void aNullDomainMessageBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler.domainFailure(new UnknownCurrencyException(null), request).getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
  }

  @Test
  void aDomainMessageWithACarriageReturnBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler.domainFailure(new UnknownCurrencyException("bad\rrate"), request).getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
  }

  @Test
  void aDomainMessageThatNamesAJdkTypeBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler
                .domainFailure(new UnknownCurrencyException("java.util.Currency"), request)
                .getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
  }

  @Test
  void aDomainMessageThatNamesAPackageBecomesAGenericDetail() {
    ProblemDetail detail =
        (ProblemDetail)
            handler
                .domainFailure(new UnknownCurrencyException("org.example.Secret"), request)
                .getBody();

    assertThat(detail.getDetail()).isEqualTo("The request is not valid");
  }
}
