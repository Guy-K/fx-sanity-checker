package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FindingTest {

  @Test
  void holdsCodeSeverityAndMessage() {
    Finding finding = new Finding(Finding.Code.STALE_QUOTE, Finding.Severity.WARN, "Quote is old");

    assertThat(finding.code()).isEqualTo(Finding.Code.STALE_QUOTE);
    assertThat(finding.severity()).isEqualTo(Finding.Severity.WARN);
    assertThat(finding.message()).isEqualTo("Quote is old");
    ValueTypeAssertions.assertValueType(
        finding,
        new Finding(Finding.Code.STALE_QUOTE, Finding.Severity.WARN, "Quote is old"),
        new Finding(Finding.Code.FUTURE_QUOTE, Finding.Severity.FAIL, "Quote is ahead"));
  }

  @Test
  void rejectsBlankOrNullParts() {
    assertThatThrownBy(() -> new Finding(Finding.Code.STALE_QUOTE, Finding.Severity.WARN, " "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("message must not be blank");
    assertThatThrownBy(() -> new Finding(null, Finding.Severity.WARN, "Quote is old"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Finding(Finding.Code.STALE_QUOTE, null, "Quote is old"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new Finding(Finding.Code.STALE_QUOTE, Finding.Severity.WARN, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void exposesEveryRuleCodeSeverityAndStatus() {
    assertThat(Finding.Code.values())
        .containsExactly(
            Finding.Code.NON_POSITIVE_PRICE,
            Finding.Code.CROSSED_OR_LOCKED,
            Finding.Code.SPREAD_TOO_WIDE,
            Finding.Code.DEVIATION_TOO_LARGE,
            Finding.Code.STALE_QUOTE,
            Finding.Code.FUTURE_QUOTE,
            Finding.Code.STALE_REFERENCE);
    assertThat(Finding.Code.valueOf("DEVIATION_TOO_LARGE"))
        .isEqualTo(Finding.Code.DEVIATION_TOO_LARGE);
    assertThat(Finding.Severity.values())
        .containsExactly(Finding.Severity.WARN, Finding.Severity.FAIL);
    assertThat(Finding.Severity.valueOf("FAIL")).isEqualTo(Finding.Severity.FAIL);
    assertThat(Status.values()).containsExactly(Status.PASS, Status.WARN, Status.FAIL);
    assertThat(Status.valueOf("WARN")).isEqualTo(Status.WARN);
  }
}
