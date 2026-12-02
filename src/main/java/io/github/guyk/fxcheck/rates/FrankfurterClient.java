package io.github.guyk.fxcheck.rates;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP client for the Frankfurter API. Timeouts are fixed; the base URL comes from configuration.
 */
public final class FrankfurterClient {

  static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  private FrankfurterClient() {}

  public static RestClient.Builder builder() {
    return RestClient.builder()
        .requestFactory(requestFactory())
        .configureMessageConverters(converters ->
            converters
                .disableDefaults()
                .withJsonConverter(new JacksonJsonHttpMessageConverter(jsonMapper())));
  }

  static JdkClientHttpRequestFactory requestFactory() {
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(READ_TIMEOUT);
    return factory;
  }

  private static JsonMapper jsonMapper() {
    return JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .build();
  }
}
