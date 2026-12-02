package io.github.guyk.fxcheck.config;

import io.github.guyk.fxcheck.domain.ReferenceRateProvider;
import io.github.guyk.fxcheck.rates.FrankfurterClient;
import io.github.guyk.fxcheck.rates.FrankfurterRateProvider;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(FrankfurterProperties.class)
public class FrankfurterConfig {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  RestClient frankfurterRestClient() {
    return FrankfurterClient.builder().build();
  }

  @Bean
  ReferenceRateProvider frankfurterRateProvider(
      RestClient frankfurterRestClient, FrankfurterProperties properties, Clock clock) {
    return new FrankfurterRateProvider(frankfurterRestClient, properties.baseUrl(), clock);
  }
}
