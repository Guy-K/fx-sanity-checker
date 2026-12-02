package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class QuoteCheckResultTest {

  private static final Finding WARNING =
      new Finding(Finding.Code.STALE_QUOTE, Finding.Severity.WARN, "Quote is old");

  @Test
  void copiesTheFindingsAndKeepsTheNumbers() {
    List<Finding> findings = new ArrayList<>();
    findings.add(WARNING);
    BigDecimal mid = new BigDecimal("1.084200");

    QuoteCheckResult result =
        new QuoteCheckResult(
            Status.WARN, findings, mid, mid, new BigDecimal("1.8"), BigDecimal.ZERO);
    findings.clear();

    assertThat(result.status()).isEqualTo(Status.WARN);
    assertThat(result.findings()).containsExactly(WARNING);
    assertThat(result.mid()).isEqualTo(mid);
    assertThat(result.referenceRate()).isEqualTo(mid);
    assertThat(result.spreadBps()).isEqualByComparingTo("1.8");
    assertThat(result.deviationBps()).isEqualByComparingTo("0");
    assertThatThrownBy(() -> result.findings().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    ValueTypeAssertions.assertValueType(
        result,
        new QuoteCheckResult(
            Status.WARN, List.of(WARNING), mid, mid, new BigDecimal("1.8"), BigDecimal.ZERO),
        new QuoteCheckResult(
            Status.PASS, List.of(), mid, mid, new BigDecimal("1.8"), BigDecimal.ZERO));
  }

  @Test
  void allowsNullMathsWhenAFailRuleSkippedIt() {
    QuoteCheckResult result = new QuoteCheckResult(Status.FAIL, List.of(), null, null, null, null);

    assertThat(result.mid()).isNull();
    assertThat(result.referenceRate()).isNull();
    assertThat(result.spreadBps()).isNull();
    assertThat(result.deviationBps()).isNull();
  }

  @Test
  void rejectsANullStatusFindingsOrANullFinding() {
    assertThatThrownBy(() -> new QuoteCheckResult(null, List.of(), null, null, null, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new QuoteCheckResult(Status.PASS, null, null, null, null, null))
        .isInstanceOf(NullPointerException.class);

    List<Finding> findings = new ArrayList<>();
    findings.add(null);
    assertThatThrownBy(() -> new QuoteCheckResult(Status.FAIL, findings, null, null, null, null))
        .isInstanceOf(NullPointerException.class);
  }
}
