package io.github.guyk.fxcheck.config;

import io.github.guyk.fxcheck.domain.QuoteChecker;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;

/**
 * Wires the quote checker to the configured policy and reads JSON amounts as {@code BigDecimal}.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(QuoteCheckPolicyProperties.class)
public class QuoteCheckConfig {

  @Bean
  QuoteChecker quoteChecker(Clock clock, QuoteCheckPolicyProperties properties) {
    return new QuoteChecker(clock, properties.toPolicy(), properties.toPairPolicies());
  }

  @Bean
  JsonMapperBuilderCustomizer quoteAmountsUseBigDecimal() {
    return builder -> builder.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  }
}
