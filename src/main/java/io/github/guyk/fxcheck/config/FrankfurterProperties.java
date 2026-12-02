package io.github.guyk.fxcheck.config;

import java.net.URI;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Where reference rates are fetched from. The value is configuration, never a request field. */
@ConfigurationProperties(prefix = "fxcheck.frankfurter")
public record FrankfurterProperties(@DefaultValue("https://api.frankfurter.dev/v1") URI baseUrl) {

  public FrankfurterProperties {
    Objects.requireNonNull(baseUrl, "baseUrl");
    if (!"https".equalsIgnoreCase(baseUrl.getScheme())
        && !"http".equalsIgnoreCase(baseUrl.getScheme())) {
      throw new IllegalArgumentException("Frankfurter base URL must use http or https");
    }
  }
}
