package io.github.guyk.fxcheck.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.guyk.fxcheck.domain.QuoteCheckPolicy;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class QuoteCheckPolicyPropertiesTest {

  @Test
  void mapsOntoTheDomainPolicy() {
    QuoteCheckPolicyProperties properties =
        new QuoteCheckPolicyProperties(20, 100, Duration.ofMinutes(5), 4);

    assertThat(properties.toPolicy()).isEqualTo(QuoteCheckPolicy.defaults());
  }

  @Test
  void rejectsANullQuoteAge() {
    assertThatThrownBy(() -> new QuoteCheckPolicyProperties(20, 100, null, 4))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("maxQuoteAge");
  }
}
