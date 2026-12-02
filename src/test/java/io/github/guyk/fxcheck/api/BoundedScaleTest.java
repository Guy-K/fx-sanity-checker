package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class BoundedScaleTest {

  private final BoundedScale.Validator validator = new BoundedScale.Validator();

  @ParameterizedTest(name = "{0}")
  @MethodSource("scales")
  void scaleIsLimitedAndTheSignIsLeftAlone(String name, BigDecimal value, boolean valid) {
    assertThat(validator.isValid(value, null)).as(name).isEqualTo(valid);
  }

  static Stream<Arguments> scales() {
    return Stream.of(
        Arguments.of("null", null, true),
        Arguments.of("zero", BigDecimal.ZERO, true),
        Arguments.of("negative price", new BigDecimal("-1.5"), true),
        Arguments.of("scaled zero", new BigDecimal("0.00"), true),
        Arguments.of("limit", new BigDecimal(BigInteger.ONE, BoundedScale.MAX_SCALE), true),
        Arguments.of(
            "negative-scale limit", new BigDecimal(BigInteger.ONE, -BoundedScale.MAX_SCALE), true),
        Arguments.of(
            "one past the limit",
            new BigDecimal(BigInteger.ONE, BoundedScale.MAX_SCALE + 1),
            false),
        Arguments.of(
            "one past the limit on the other side",
            new BigDecimal(BigInteger.ONE, -(BoundedScale.MAX_SCALE + 1)),
            false),
        Arguments.of("huge positive scale", new BigDecimal(BigInteger.ONE, 1_000_000_000), false),
        Arguments.of("huge negative scale", new BigDecimal(BigInteger.ONE, -1_000_000_000), false));
  }
}
