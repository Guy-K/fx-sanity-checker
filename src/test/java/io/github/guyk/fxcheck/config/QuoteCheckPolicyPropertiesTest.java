package io.github.guyk.fxcheck.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class QuoteCheckPolicyPropertiesTest {

  @Test
  void mapsOntoTheDomainPolicy() {
    QuoteCheckPolicyProperties properties =
        new QuoteCheckPolicyProperties(20, 100, Duration.ofMinutes(5), 4);

    assertThat(properties.toPolicy()).isEqualTo(QuoteCheckPolicy.defaults());
  }

  @Test
  void keepsZeroLimits() {
    QuoteCheckPolicyProperties properties = new QuoteCheckPolicyProperties(0, 0, Duration.ZERO, 0);

    assertThat(properties.toPolicy()).isEqualTo(new QuoteCheckPolicy(0, 0, Duration.ZERO, 0));
  }

  @Test
  void rejectsANullQuoteAge() {
    assertThatThrownBy(() -> new QuoteCheckPolicyProperties(20, 100, null, 4))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("maxQuoteAge");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("negativeLimits")
  void rejectsANegativeLimit(
      String name, int spread, int deviation, Duration age, int days, String field) {
    assertThatThrownBy(() -> new QuoteCheckPolicyProperties(spread, deviation, age, days))
        .as(name)
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(field + " must be zero or positive");
  }

  static Stream<Arguments> negativeLimits() {
    Duration fiveMinutes = Duration.ofMinutes(5);
    return Stream.of(
        Arguments.of("spread", -1, 100, fiveMinutes, 4, "maxSpreadBps"),
        Arguments.of("deviation", 20, -1, fiveMinutes, 4, "maxDeviationBps"),
        Arguments.of("quote age", 20, 100, Duration.ofNanos(-1), 4, "maxQuoteAge"),
        Arguments.of("reference age", 20, 100, fiveMinutes, -1, "maxReferenceAgeDays"));
  }
}
