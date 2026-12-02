package io.github.guyk.fxcheck.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DistinctCurrenciesTest {

  @Test
  void aNullQueryIsNotADuplicateOfTheFieldChecks() {
    assertThat(new DistinctCurrencies.Validator().isValid(null, null)).isTrue();
  }
}
