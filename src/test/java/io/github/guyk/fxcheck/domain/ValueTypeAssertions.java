package io.github.guyk.fxcheck.domain;

import static org.assertj.core.api.Assertions.assertThat;

final class ValueTypeAssertions {

  private ValueTypeAssertions() {}

  static <T> void assertValueType(T value, T equal, T different) {
    assertThat(value).isEqualTo(value);
    assertThat(value).isEqualTo(equal);
    assertThat(equal).isEqualTo(value);
    assertThat(value.hashCode()).isEqualTo(equal.hashCode());
    assertThat(value).isNotEqualTo(different);
    assertThat(value).isNotEqualTo(null);
    assertThat(value).isNotEqualTo(new Object());
    assertThat(value.hashCode()).isNotZero();
    assertThat(value.toString()).isNotBlank();
  }
}
