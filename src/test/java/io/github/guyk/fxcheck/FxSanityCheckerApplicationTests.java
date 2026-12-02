package io.github.guyk.fxcheck;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.guyk.fxcheck.config.FrankfurterProperties;
import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.rates.FrankfurterRateProvider;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class FxSanityCheckerApplicationTests {

  private final FrankfurterProperties properties;
  private final ReferenceRateProvider rates;

  @Autowired
  FxSanityCheckerApplicationTests(FrankfurterProperties properties, ReferenceRateProvider rates) {
    this.properties = properties;
    this.rates = rates;
  }

  @Test
  void contextLoadsTheFrankfurterProviderFromConfiguration() {
    assertThat(properties.baseUrl()).isEqualTo(URI.create("https://api.frankfurter.dev/v1"));
    assertThat(rates).isInstanceOf(FrankfurterRateProvider.class);
  }
}
