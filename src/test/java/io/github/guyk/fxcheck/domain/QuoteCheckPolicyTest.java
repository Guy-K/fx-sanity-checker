package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class QuoteCheckPolicyTest {

  @Test
  void defaults_areTwentyBpsSpreadOneHundredBpsDeviationFiveMinutesAndFourDays() {
    QuoteCheckPolicy policy = QuoteCheckPolicy.defaults();

    assertThat(policy.maxSpreadBps()).isEqualTo(20);
    assertThat(policy.maxDeviationBps()).isEqualTo(100);
    assertThat(policy.maxQuoteAge()).isEqualTo(Duration.ofMinutes(5));
    assertThat(policy.maxReferenceAgeDays()).isEqualTo(4);
    ValueTypeAssertions.assertValueType(
        policy,
        QuoteCheckPolicy.defaults(),
        new QuoteCheckPolicy(21, 100, Duration.ofMinutes(5), 4));
  }

  @Test
  void keepsExplicitLimitsIncludingZero() {
    QuoteCheckPolicy policy = new QuoteCheckPolicy(0, 0, Duration.ZERO, 0);

    assertThat(policy.maxSpreadBps()).isZero();
    assertThat(policy.maxDeviationBps()).isZero();
    assertThat(policy.maxQuoteAge()).isZero();
    assertThat(policy.maxReferenceAgeDays()).isZero();
  }

  @Test
  void rejectsANullQuoteAge() {
    assertThatThrownBy(() -> new QuoteCheckPolicy(20, 100, null, 4))
        .isInstanceOf(NullPointerException.class);
  }
}
