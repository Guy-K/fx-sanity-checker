package io.github.guyk.fxcheck.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.Test;

class FrankfurterPropertiesTest {

  @Test
  void acceptsHttpAndHttps() {
    assertThat(new FrankfurterProperties(URI.create("https://api.frankfurter.dev/v1")).baseUrl())
        .isEqualTo(URI.create("https://api.frankfurter.dev/v1"));
    assertThat(new FrankfurterProperties(URI.create("http://localhost:9/v1")).baseUrl())
        .hasScheme("http");
  }

  @Test
  void rejectsABaseUrlThatIsNotHttp() {
    assertThatThrownBy(() -> new FrankfurterProperties(URI.create("file:/tmp/rates.json")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Frankfurter base URL must use http or https");
  }

  @Test
  void rejectsABaseUrlWithNoScheme() {
    assertThatThrownBy(() -> new FrankfurterProperties(URI.create("/v1")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsANullBaseUrl() {
    assertThatThrownBy(() -> new FrankfurterProperties(null))
        .isInstanceOf(NullPointerException.class);
  }
}
